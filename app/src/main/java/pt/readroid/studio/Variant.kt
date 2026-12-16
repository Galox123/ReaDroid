package pt.readroid.studio

import android.net.Uri
import android.security.keystore.*
import org.json.JSONObject
import java.io.*
import java.security.*
import java.util.zip.*

private fun block(bytes:ByteArray)=number(bytes.size)+bytes
private fun wide(n:Int)=number(n)+number(0)
private fun sign(input:File,dest:File){
    val alias="readroid.personal.1"
    val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    if(!store.containsAlias(alias)){
        KeyPairGenerator.getInstance("RSA","AndroidKeyStore").apply{
            initialize(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                .setDigests(KeyProperties.DIGEST_SHA256).setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .setKeySize(2048).build())
        }.generateKeyPair()
    }
    val cert=store.getCertificate(alias)
    val key=store.getKey(alias,null) as PrivateKey
    RandomAccessFile(input,"r").use{r->
        val offset=r.length().toInt()-22
        val end=ByteArray(22)
        r.seek(offset.toLong());r.readFully(end)
        require(end.le().getInt(0)==0x06054b50)
        val cd=end.le().getInt(16)
        require(cd in 1 until offset)
        r.seek(0)
        val buf=ByteArray(1048576)
        val chunks=ByteArrayOutputStream()
        val sha=MessageDigest.getInstance("SHA-256")
        for(len in intArrayOf(cd,offset-cd,22)){
            var left=len
            while(left>0){
                val n=minOf(left,buf.size)
                r.readFully(buf,0,n)
                sha.update(0xa5.toByte());sha.update(number(n));sha.update(buf,0,n)
                chunks.write(sha.digest());left-=n
            }
        }
        sha.update(0x5a.toByte());sha.update(number(chunks.size()/32))
        val digest=sha.digest(chunks.toByteArray())
        val alg=number(0x0103)
        val signed=block(block(alg+block(digest)))+block(block(cert.encoded))+number(0)
        val signature=Signature.getInstance("SHA256withRSA").run{initSign(key);update(signed);sign()}
        check(Signature.getInstance("SHA256withRSA").run{initVerify(cert.publicKey);update(signed);verify(signature)})
        val signer=block(signed)+block(block(alg+block(signature)))+block(cert.publicKey.encoded)
        val pair=number(0x7109871a)+block(block(signer))
        val len=wide(pair.size+32)
        val section=len+wide(pair.size)+pair+len+"APK Sig Block 42".toByteArray()
        end.le().putInt(16,cd+section.size)
        r.seek(0)
        dest.outputStream().use{out->
            fun copy(n:Int){var left=n;while(left>0){val k=minOf(buf.size,left);r.readFully(buf,0,k);out.write(buf,0,k);left-=k}}
            copy(cd);out.write(section);copy(offset-cd);out.write(end)
        }
    }
}

data class Change(val label:String,val from:String="",val to:String=""){
    fun valid():Change{
        require(label.isNotBlank() && label.length<=60 && listOf(label,from,to).all{it.length<=160 && it.none{c->c.isISOControl()}}){"Nome ou texto inválido."}
        if(from.isNotEmpty() || to.isNotEmpty()){
            require(from.isNotBlank() && to.isNotBlank() && from!=to && listOf(from,to).none{it.contains('%') || it.contains('/') || it.startsWith("@")}){"Escolhe texto simples sem formatos ou caminhos."}
        }
        return this
    }
}
fun proposal(a:Answer):Change{
    require(!a.partial){"A proposta ficou incompleta."}
    val o=JSONObject(a.body.trim().removePrefix("```json").removeSuffix("```").trim())
    require(o.keys().asSequence().all{it in setOf("label","from","to") && o.get(it) is String}){"Alteração não suportada."}
    return Change(o.getString("label"),o.optString("from"),o.optString("to")).valid()
}
fun Engine.variant(j:JSONObject,uri:Uri?,change:Change):String{
    change.valid()
    val old=j.getString("package")
    val target=old+".rdcopy"
    require(j.optInt("splits")==0 && j.getLong("size")<=200000000 && target.length<220){"Só APK único até 200 MB."}
    val dir=java.nio.file.Files.createTempDirectory(ctx.cacheDir.toPath(),"variant").toFile()
    try{
        val src=File(dir,"original.apk")
        val tmp=File(dir,"unsigned.apk")
        val out=File(dir,"signed.apk")
        val stream=if(uri!=null)requireNotNull(ctx.contentResolver.openInputStream(uri)) else FileInputStream(ctx.packageManager.getApplicationInfo(old,0).sourceDir)
        val hash=src.outputStream().use{transfer(stream,it,200000000)}
        require(hash==j.getString("sha256")){"O APK selecionado não corresponde ao projeto."}
        val dex=mutableMapOf<String,String>()
        var textDone=change.from.isEmpty()
        ZipFile(src).use{zip->
            require(zip.size()<60000 && zip.entries().asSequence().sumOf{it.size}<=500000000L){"Arquivo demasiado grande para editar."}
            val file=FileOutputStream(tmp)
            ZipOutputStream(file).use{z->
                z.setLevel(3)
                for(e in zip.entries()){
                    val name=e.name
                    if(e.isDirectory || Regex("META-INF/[^/]+[.](RSA|DSA|EC|SF|MF)",RegexOption.IGNORE_CASE).matches(name))continue
                    val bytes=when{
                        name=="AndroidManifest.xml"->patchManifest(zip.getInputStream(e).use{it.readBytes()},old,target,change.label)
                        name=="resources.arsc" && !textDone->{
                            require(e.size<=16000000){"Tabela de textos demasiado grande."}
                            textDone=true
                            patchText(zip.getInputStream(e).use{it.readBytes()},change.from,change.to)
                        }
                        else->null
                    }
                    val entry=ZipEntry(name)
                    if(e.method==ZipEntry.STORED || name=="resources.arsc" || name.endsWith(".so")){
                        entry.method=ZipEntry.STORED
                        entry.size=bytes?.size?.toLong()?:e.size
                        entry.compressedSize=entry.size
                        entry.crc=if(bytes==null)e.crc else CRC32().apply{update(bytes)}.value
                        val align=if(name.endsWith(".so"))16384 else 4
                        val pos=file.channel.position()+30+name.toByteArray().size
                        val padding=((align-pos%align)%align).toInt()
                        if(padding!=0){
                            val total=if(padding<4)padding+align else padding
                            entry.extra=ByteArray(total).apply{le().putShort(0,0x5252.toShort());le().putShort(2,(total-4).toShort())}
                        }
                    }
                    z.putNextEntry(entry)
                    if(bytes!=null)z.write(bytes)
                    else if(name.endsWith(".dex"))dex[name]=transfer(zip.getInputStream(e),z,200000000)
                    else zip.getInputStream(e).use{it.copyTo(z,65536)}
                    z.closeEntry()
                }
            }
        }
        require(textDone){"Recurso inexistente."}
        sign(tmp,out)
        val meta=ctx.packageManager.getPackageArchiveInfo(out.path,android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
        check(meta?.packageName==target && meta.signingInfo!=null){"O Android rejeitou o pacote criado."}
        ZipFile(out).use{zip->for((k,v) in dex)check(transfer(zip.getInputStream(zip.getEntry(k)),null,200000000)==v)}
        return publish("Editado_"+hash.take(8)+"_"+System.currentTimeMillis()+".apk","application/vnd.android.package-archive",out)
    }finally{dir.deleteRecursively()}
}

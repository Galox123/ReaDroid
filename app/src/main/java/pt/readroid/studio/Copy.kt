package pt.readroid.studio

import android.net.Uri
import android.provider.MediaStore
import android.content.ContentValues
import java.io.*
import java.security.MessageDigest
import java.util.zip.*
import org.json.*

private fun transfer(input:InputStream,out:OutputStream?,limit:Long):String{
    val md=MessageDigest.getInstance("SHA-256")
    val buf=ByteArray(65536)
    var size=0L
    input.use{
        while(true){
            val n=it.read(buf)
            if(n<0)break
            size+=n;require(size<=limit){"Limite de tamanho excedido."}
            md.update(buf,0,n);out?.write(buf,0,n)
        }
    }
    return md.digest().joinToString(""){"%02x".format(it)}
}

private fun Engine.publish(name:String,mime:String,f:File):String{
    val r=ctx.contentResolver
    val values=ContentValues().apply{
        put("_display_name",name)
        put("mime_type",mime);put("relative_path","Download/");put("is_pending",1)
    }
    val hash=transfer(f.inputStream(),null,f.length())
    val uri=requireNotNull(r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values))
    try{
        requireNotNull(r.openOutputStream(uri)).use{f.inputStream().use{src->src.copyTo(it)}}
        check(transfer(requireNotNull(r.openInputStream(uri)),null,f.length())==hash){"A verificação da cópia falhou."}
        values.clear();values.put("is_pending",0)
        check(r.update(uri,values,null,null)==1)
        return "Downloads/"+name
    }catch(t:Throwable){r.delete(uri,null,null);throw t}
}

fun Engine.backup(j:JSONObject,uri:Uri?):String{
    val f=File.createTempFile("copy",".tmp",ctx.cacheDir)
    try{
        val pkg=j.getString("package")
        val info=if(uri==null)ctx.packageManager.getApplicationInfo(pkg,0) else null
        val splits=info?.splitSourceDirs?.toList().orEmpty()
        val expected=j.getString("sha256")
        fun base(out:OutputStream){
            val src=if(uri==null)FileInputStream(requireNotNull(info).sourceDir) else requireNotNull(ctx.contentResolver.openInputStream(uri))
            check(transfer(src,out,500000000)==expected){"O APK mudou ou é outro ficheiro. Volta a analisar a versão correta."}
        }
        val name="Copia_"+expected.take(10)+"_"+System.currentTimeMillis()
        if(splits.isEmpty()){
            f.outputStream().use{base(it)}
            return publish(name+".apk","application/vnd.android.package-archive",f)
        }
        require(splits.size<=128 && splits.sumOf{File(it).length()}<=1000000000L){"Módulos demasiado grandes."}
        val hashes=JSONObject().put("base.apk",expected)
        ZipOutputStream(f.outputStream().buffered()).use{zip->
            zip.setLevel(0)
            zip.putNextEntry(ZipEntry("base.apk"));base(zip);zip.closeEntry()
            splits.forEachIndexed{i,path->
                val key="split_"+i+".apk"
                zip.putNextEntry(ZipEntry(key))
                hashes.put(key,transfer(FileInputStream(path),zip,500000000))
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("SHA256.json"));zip.write(hashes.toString(2).toByteArray());zip.closeEntry()
        }
        ZipFile(f).use{z->for(k in hashes.keys())check(transfer(z.getInputStream(z.getEntry(k)),null,500000000)==hashes.getString(k))}
        return publish(name+".zip","application/zip",f)
    }finally{f.delete()}
}

fun Engine.project(j:JSONObject):String{
    val f=File.createTempFile("project",".zip",ctx.cacheDir)
    try{
        val files=projectFiles(j)
        ZipOutputStream(f.outputStream()).use{z->
            for((path,body) in files){z.putNextEntry(ZipEntry(path));z.write(body.toByteArray());z.closeEntry()}
        }
        ZipFile(f).use{zip->for((path,body) in files)check(zip.getInputStream(zip.getEntry(path)).bufferedReader().use{it.readText()}==body)}
        return publish("Projeto_"+j.getString("sha256").take(10)+"_"+System.currentTimeMillis()+".zip","application/zip",f)
    }finally{f.delete()}
}

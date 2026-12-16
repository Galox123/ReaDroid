package pt.readroid.studio

import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.security.keystore.*
import android.util.Base64
import org.json.*
import java.io.*
import java.net.*
import java.security.*
import java.util.zip.ZipFile
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

class Engine(val ctx: Context) {
    val prefs = ctx.getSharedPreferences("settings",0)
    private val dir = File(ctx.filesDir,"projects").apply { mkdirs() }
    fun projects() = dir.listFiles().orEmpty().filter { it.extension=="json" }.sortedByDescending { it.lastModified() }
        .mapNotNull { runCatching { JSONObject(it.readText()) }.getOrNull() }
    private fun path(id:String):File {
        require(id.matches(Regex("[0-9a-f]{64}")))
        return File(dir,id+".json")
    }
    fun save(j:JSONObject) {
        val dest=path(j.getString("sha256"))
        val tmp=File.createTempFile("project",".tmp",dir)
        try { tmp.writeText(j.toString()); android.system.Os.rename(tmp.path,dest.path) } finally { tmp.delete() }
    }
    fun delete(j:JSONObject) { check(path(j.getString("sha256")).delete()) }
    fun installed():List<Pair<String,String>> {
        val pm=ctx.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }.distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
    }
    fun inspect(uri:Uri?,pkg:String?):JSONObject {
        val pm=ctx.packageManager
        val info=pkg?.let { pm.getApplicationInfo(it,0) }
        val tmp=File.createTempFile("analysis",".apk",ctx.cacheDir)
        try {
            val stream=if(uri!=null) ctx.contentResolver.openInputStream(uri) else FileInputStream(requireNotNull(info).sourceDir)
            val digest=MessageDigest.getInstance("SHA-256")
            var size=0L
            requireNotNull(stream).use { input -> tmp.outputStream().use { out ->
                val buf=ByteArray(65536)
                while(true) {
                    val n=input.read(buf)
                    if(n<0)break
                    size+=n
                    require(size<=500000000) { "O ficheiro excede 500 MB." }
                    digest.update(buf,0,n); out.write(buf,0,n)
                }
            }}
            val hash=digest.digest().joinToString("") { "%02x".format(it) }
            val names=hashSetOf<String>()
            val deep:JSONObject
            var bytes=0L
            ZipFile(tmp).use { zip ->
                for(e in zip.entries()) {
                    val name=e.name
                    require(names.add(name) && names.size<=100000 && e.size>=0 && e.size<=2000000000L-bytes &&
                        !name.contains('\\') && name.trimEnd('/').split('/').none { it=="" || it==".." || it=="." }) { "Arquivo inválido ou demasiado grande." }
                    bytes+=e.size
                }
                require((zip.getEntry("AndroidManifest.xml")?.size ?: 0L) in 1L..2000000L) { "Manifesto Android inválido." }
                deep=Inventory().scan(zip,names)
            }
            val dex=names.count { it.matches(Regex("classes[0-9]*[.]dex")) }
            require(dex>0) { "Sem DEX. Seleciona o APK base." }
            val meta=pm.getPackageArchiveInfo(tmp.path,PackageManager.GET_ACTIVITIES or PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or PackageManager.GET_PROVIDERS or PackageManager.GET_RECEIVERS)
                ?: error("Não foi possível ler o manifesto.")
            val id=meta.packageName
            if(pkg!=null) require(id==pkg)
            val title=info?.loadLabel(pm)?.toString() ?: runCatching {
                val ai=requireNotNull(meta.applicationInfo);ai.sourceDir=tmp.path;ai.publicSourceDir=tmp.path;ai.loadLabel(pm).toString()
            }.getOrDefault(id)
            val views=runCatching {
                val ai=requireNotNull(meta.applicationInfo)
                ai.sourceDir=tmp.path;ai.publicSourceDir=tmp.path
                readViews(pm.getResourcesForApplication(ai),id,names)
            }.getOrDefault(JSONArray())
            val modules=inspectModules(info?.splitSourceDirs?.toList().orEmpty())
            val old=path(hash).takeIf { it.isFile }?.let { JSONObject(it.readText()) }
            val report=JSONObject().put("name",title.take(100)).put("package",id).put("version",meta.versionName ?: "?")
                .put("views",views).put("installed",pkg!=null).put("modules",modules).put("deep",deep).put("splits",info?.splitSourceDirs?.size ?: 0).put("targetSdk",meta.applicationInfo?.targetSdkVersion ?: 0).put("minSdk",meta.applicationInfo?.minSdkVersion ?: 0)
                .put("sha256",hash).put("size",size).put("dex",dex).put("files",names.size)
                .put("layouts",names.count { it.startsWith("res/layout") && it.endsWith(".xml") })
                .put("resources",names.count { it.startsWith("res/") && !it.endsWith("/") })
                .put("native",names.count { it.startsWith("lib/") && it.endsWith(".so") })
                .put("permissions",JSONArray(meta.requestedPermissions.orEmpty().toList()))
                .put("activities",JSONArray(meta.activities.orEmpty().map { it.name }))
                .put("services",meta.services.orEmpty().size).put("receivers",meta.receivers.orEmpty().size)
                .put("providers",meta.providers.orEmpty().size)
                .put("scope",when{
                    modules.getInt("read")<modules.getInt("total") || modules.getInt("unreadDex")>0 || deep.getInt("dexRead")<dex -> "Índice parcial · vê a cobertura em Motor"
                    modules.getInt("total")>0 -> "APK base + "+modules.getInt("read")+" módulos · ver Motor"
                    else -> "Análise estática de um APK"
                })
                .put("notes",old?.optString("notes") ?: "").put("ai",old?.optString("ai") ?: "")
            for(k in listOf("partial","author","reason")) if(old?.has(k)==true)report.put(k,old.get(k))
            report.put("facts",facts(report))
            save(report)
            return report
        } finally { tmp.delete() }
    }
    fun export(j:JSONObject):String {
        val resolver=ctx.contentResolver
        val name="ReaDroid_"+j.getString("sha256").take(10)+"_"+System.currentTimeMillis()+".txt"
        val data=("ReaDroid 4.0 Alpha\n"+j.toString(2)+"\n").toByteArray()
        val values=ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME,name)
            put(MediaStore.MediaColumns.MIME_TYPE,"text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/")
            put(MediaStore.MediaColumns.IS_PENDING,1)
        }
        val uri=requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values))
        try {
            requireNotNull(resolver.openOutputStream(uri)).use { it.write(data) }
            requireNotNull(resolver.openInputStream(uri)).use { check(it.readBytes().contentEquals(data)) }
            values.clear();values.put(MediaStore.MediaColumns.IS_PENDING,0)
            check(resolver.update(uri,values,null,null)==1)
            return "Downloads/"+name
        } catch(e:Exception) { resolver.delete(uri,null,null);throw e }
    }
    private fun key():SecretKey {
        val ks=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return ks.getKey("nim",null) as? SecretKey ?: KeyGenerator.getInstance("AES","AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("nim",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
        }.generateKey()
    }
    val provider get()=prefs.getString("active","NVIDIA")!!
    fun endpoint(p:String)=providers.getValue(p).ifEmpty{prefs.getString("endpoint","").orEmpty()}
    fun model(p:String)=prefs.getString("model.$p",if(p=="NVIDIA")"nvidia/nemotron-3.5-super-vl-120b-a12b" else "")!!
    fun has(p:String)=prefs.contains("secret.$p")
    fun configure(p:String,m:String,url:String,token:String){
        require(m.length in 1..160 && m.none{it.isWhitespace() || it.isISOControl()}){"Indica o identificador do modelo."}
        val dest=if(p=="Personalizado")url else providers.getValue(p)
        validateEndpoint(dest)
        val edit=prefs.edit().putString("active",p).putString("model.$p",m)
        if(p=="Personalizado")edit.putString("endpoint",dest)
        if(token.isNotBlank()){
            require(token.length in 6..4096 && token.all{it.code in 33..126}){"Verifica a chave API."}
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE,key())
            cipher.updateAAD((p+"|"+dest).toByteArray())
            edit.putString("secret.$p",Base64.encodeToString(cipher.iv+cipher.doFinal(token.toByteArray()),Base64.NO_WRAP))
        }else require(has(p) && dest==endpoint(p)){"Para este endereço, insere uma chave própria."}
        check(edit.commit())
    }
    fun brief(j:JSONObject) = JSONObject().apply {
        for(k in listOf("dex","files","layouts","resources","native","services","receivers","providers","targetSdk","minSdk","splits")) put(k,j.optInt(k))
        for(k in listOf("activities","permissions")) put(k,j.getJSONArray(k).length())
        j.optJSONObject("modules")?.let{ mod->
            put("modulesRead",mod.getInt("read"))
            val items=mod.getJSONArray("items")
            for(k in listOf("native","resources","dex"))put("split_"+k,(0 until items.length()).sumOf{items.getJSONObject(it).getInt(k)})
            put("moduleDexSkipped",mod.getInt("unreadDex"))
        }
        j.optJSONObject("deep")?.let { d->
            for(k in listOf("classes","methodIds","dexRead","frameworks"))put(k,d.opt(k))
            put("possibleScreens",d.getJSONArray("candidates").length())
        }
    }.toString()
    fun ask(j:JSONObject?=null,more:Boolean=false,instruction:String?=null):Answer {
        val p=provider
        val dest=endpoint(p)
        validateEndpoint(dest)
        val saved=Base64.decode(requireNotNull(prefs.getString("secret.$p",null)),Base64.NO_WRAP)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,saved,0,12))
        cipher.updateAAD((p+"|"+dest).toByteArray())
        val secret=String(cipher.doFinal(saved.copyOfRange(12,saved.size)))
        val con=URL(dest).openConnection() as javax.net.ssl.HttpsURLConnection
        try {
            con.instanceFollowRedirects=false;con.connectTimeout=15000;con.readTimeout=90000
            con.requestMethod="POST";con.doOutput=true
            con.setRequestProperty("Authorization","Bearer "+secret)
            con.setRequestProperty("Content-Type","application/json")
            val msg=if(instruction!=null)"És editor de recursos Android. Só podes mudar o nome da aplicação (label) e opcionalmente substituir uma única cadeia literal de resources.arsc (from e to). Devolve exclusivamente JSON com label, from, to. Para só mudar o nome usa strings vazias em from e to. Não inventes texto original. Para pedidos fora deste âmbito responde com {}. Pedido: "+instruction else if(j==null)"Reply with OK." else "Seleciona os testes mais úteis para validar uma reconstrução independente. Responde apenas com um objeto JSON com a chave tests e uma lista de 1 a 5 identificadores válidos. Sem texto adicional. Opções "+JSONObject(checks(j)).toString()+" Dados "+brief(j)
            val payload=requestBody(p,model(p),msg,if(more)j?.optString("ai").orEmpty().takeLast(3000) else "",j==null)
            con.outputStream.use { it.write(payload.toString().toByteArray()) }
            val code=con.responseCode
            if(code !in 200..299)error("$p · HTTP $code · "+when(code){
                401,403->"Verifica a chave e o acesso ao modelo."
                400,404,422->"Verifica o modelo, endereço e compatibilidade Chat Completions."
                429->"Limite atingido. Verifica a quota e tenta mais tarde."
                else->"Serviço indisponível. Tenta mais tarde."
            })
            val text=con.inputStream.bufferedReader().use{r->
                val buf=CharArray(4096);val out=StringBuilder()
                while(true){val n=r.read(buf);if(n<0)break;check(out.length+n<=2000000){"Resposta demasiado grande."};out.append(buf,0,n)}
                out.toString()
            }
            val answer=parseAnswer(text.replace(secret,"[ocultado]"))
            return if(j==null)answer else verifiedPlan(j,answer)
        }finally { con.disconnect() }
    }
}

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
            var bytes=0L
            ZipFile(tmp).use { zip ->
                for(e in zip.entries()) {
                    val name=e.name
                    require(names.add(name) && names.size<=100000 && e.size>=0 && e.size<=2000000000L-bytes &&
                        !name.contains('\\') && name.trimEnd('/').split('/').none { it=="" || it==".." || it=="." }) { "Arquivo inválido ou demasiado grande." }
                    bytes+=e.size
                }
                require((zip.getEntry("AndroidManifest.xml")?.size ?: 0L) in 1L..2000000L) { "Manifesto Android inválido." }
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
            val old=path(hash).takeIf { it.isFile }?.let { JSONObject(it.readText()) }
            val report=JSONObject().put("name",title.take(100)).put("package",id).put("version",meta.versionName ?: "?")
                .put("sha256",hash).put("size",size).put("dex",dex).put("files",names.size)
                .put("layouts",names.count { it.startsWith("res/layout") && it.endsWith(".xml") })
                .put("resources",names.count { it.startsWith("res/") && !it.endsWith("/") })
                .put("native",names.count { it.startsWith("lib/") && it.endsWith(".so") })
                .put("permissions",JSONArray(meta.requestedPermissions.orEmpty().toList()))
                .put("activities",JSONArray(meta.activities.orEmpty().map { it.name }))
                .put("services",meta.services.orEmpty().size).put("receivers",meta.receivers.orEmpty().size)
                .put("providers",meta.providers.orEmpty().size)
                .put("scope",if(info?.splitSourceDirs?.isNotEmpty()==true) "Análise parcial · apenas APK base" else "Análise estática de um APK")
                .put("notes",old?.optString("notes") ?: "").put("ai",old?.optString("ai") ?: "")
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
    fun configure(model:String,token:String) {
        require(model.matches(Regex("[a-zA-Z0-9_.-]+/[a-zA-Z0-9_.-]+"))) { "Indica o modelo no formato fornecedor/modelo." }
        val edit=prefs.edit().putString("model",model)
        if(token.isNotBlank()){
            require(token.startsWith("nvapi-") && token.length>=20 && token.none { it.isWhitespace() }) { "Formato de chave inválido." }
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE,key())
            edit.putString("secret",Base64.encodeToString(cipher.iv+cipher.doFinal(token.toByteArray()),Base64.NO_WRAP))
        }
        check(edit.commit())
    }
    fun brief(j:JSONObject) = JSONObject().apply {
        for(k in listOf("dex","files","layouts","resources","native","services","receivers","providers")) put(k,j.getInt(k))
        for(k in listOf("activities","permissions")) put(k,j.getJSONArray(k).length())
    }.toString()
    fun explain(j:JSONObject):String {
        val saved=Base64.decode(requireNotNull(prefs.getString("secret",null)),Base64.NO_WRAP)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,saved,0,12))
        val secret=String(cipher.doFinal(saved.copyOfRange(12,saved.size)))
        val con=URL("https://integrate.api.nvidia.com/v1/chat/completions").openConnection() as HttpURLConnection
        try {
            con.instanceFollowRedirects=false;con.connectTimeout=15000;con.readTimeout=90000
            con.requestMethod="POST";con.doOutput=true
            con.setRequestProperty("Authorization","Bearer "+secret)
            con.setRequestProperty("Content-Type","application/json")
            val msg="Explica em português europeu estes totais de um único APK Android. Distingue observações de hipóteses, indica limitações e sugere três testes funcionais. Não inventes funcionalidades. "+brief(j)
            val payload=JSONObject().put("model",prefs.getString("model","")).put("max_tokens",1600)
                .put("messages",JSONArray().put(JSONObject().put("role","user").put("content",msg)))
            con.outputStream.use { it.write(payload.toString().toByteArray()) }
            val code=con.responseCode
            if(code!=200) error("NVIDIA · HTTP "+code)
            val result=JSONObject(con.inputStream.bufferedReader().use { it.readText() }).getJSONArray("choices").getJSONObject(0)
            check(result.optString("finish_reason")=="stop") { "Resposta incompleta." }
            return result.getJSONObject("message").getString("content").trim().also { check(it.isNotBlank()) }
        }finally { con.disconnect() }
    }
}

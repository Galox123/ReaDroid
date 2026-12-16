package pt.readroid.studio

import java.nio.*
import java.util.zip.ZipFile
import org.json.*

class Inventory {
    private val groups=mutableMapOf<String,Int>()
    private val screens=linkedSetOf<String>()
    private val tech=linkedSetOf<String>()
    private val prefixes=mapOf("androidx.compose." to "Compose","androidx.room." to "Room","androidx.navigation." to "Navigation","retrofit2." to "Retrofit","okhttp3." to "OkHttp","kotlinx.coroutines." to "Coroutines","com.facebook.react." to "React Native","io.flutter." to "Flutter","cafe.adriel.voyager." to "Voyager","com.unity3d." to "Unity","com.getcapacitor." to "Capacitor","androidx.datastore." to "DataStore")
    private val parents=JSONArray()
    private var count=0
    private var methods=0
    private fun parse(data:ByteArray){
        require(data.size>=112 && String(data,0,4,Charsets.US_ASCII)=="dex\n")
        val b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        fun table(off:Int,stride:Int):Pair<Int,Int>{
            val size=b.getInt(off);val start=b.getInt(off+4)
            require(size in 0..1000000 && start>=0 && start<=data.size-size*stride)
            return size to start
        }
        val (ns,strings)=table(56,4);val(nt,types)=table(64,4)
        val(nc,classes)=table(96,32)
        val nm=table(88,8).first
        require(nc+count<=180000)
        val names=ArrayList<String>()
        fun descriptor(t:Int):String{
            require(t in 0 until nt)
            val s=b.getInt(types+t*4);require(s in 0 until ns)
            var p=b.getInt(strings+s*4);require(p in data.indices)
            var skip=0
            while(data[p++]<0){require(++skip<5)}
            val start=p
            while(p<data.size && p-start<320 && data[p].toInt()!=0)p++
            if(p<data.size && data[p].toInt()==0 && p-start>2 && data[start].toInt()==76)
                return String(data,start+1,p-start-2,Charsets.UTF_8).replace('/','.')
            return ""
        }
        val pending=mutableListOf<String>()
        repeat(nc){i->
            val name=descriptor(b.getInt(classes+i*32))
            if(name.isNotEmpty())names.add(name)
            val parent=b.getInt(classes+i*32+8)
            if(parent>=0 && pending.size<120 && !name.startsWith("androidx.") && listOf("Activity","Fragment","Screen","Tab").any{name.endsWith(it)}) {
                pending.add(name+" → "+descriptor(parent))
            }
        }
        pending.forEach{if(parents.length()<120)parents.put(it)}
        methods+=nm;count+=nc
        for(name in names){
            val g=name.substringBeforeLast('.',"(raiz)").split('.').take(3).joinToString(".").take(100)
            if(groups.size<12000 || g in groups)groups[g]=(groups[g]?:0)+1
            val lib=prefixes.entries.firstOrNull { name.startsWith(it.key) }
            if(lib!=null)tech.add(lib.value)
            val simple=name.substringAfterLast('.')
            if(screens.size<120 && lib==null && !name.startsWith("androidx.") && '$' !in simple &&
                listOf("Activity","Fragment","Screen","ScreenKt","Tab").any{simple.endsWith(it)}) screens.add(name)
        }
    }
    fun scan(zip:ZipFile,names:Set<String>):JSONObject{
        val dex=names.filter{Regex("classes[0-9]*[.]dex").matches(it)}
        var budget=96000000L
        var read=0
        for(n in dex){
            val e=zip.getEntry(n)?:continue
            if(e.size !in 112L..minOf(24000000L,budget))continue
            budget-=e.size
            try{
                val data=ByteArray(e.size.toInt())
                java.io.DataInputStream(zip.getInputStream(e)).use{it.readFully(data)}
                parse(data);read++
            }catch(_:Exception){continue}
        }
        return JSONObject().put("parents",parents).put("classes",count).put("methodIds",methods).put("dexRead",read)
            .put("frameworks",JSONArray(tech.toList())).put("candidates",JSONArray(screens.toList()))
            .put("packages",JSONArray(groups.entries.sortedByDescending{it.value}.take(25).map{it.key+" · "+it.value}))
            .put("abis",JSONArray(names.filter{it.startsWith("lib/") && it.endsWith(".so")}.map{it.split('/')[1].take(32)}.distinct().take(20)))
    }
}

fun inspectModules(paths:List<String>):JSONObject{
    val modules=JSONArray()
    var budget=300000000L
    var read=0
    var missed=0
    for(path in paths.take(32)){
        try {
            val file=java.io.File(path)
            require(file.length() in 1..budget)
            budget-=file.length()
            ZipFile(file).use{zip->
                require(zip.size()<=50000)
                val names=zip.entries().asSequence().map{it.name}.toSet()
                require("AndroidManifest.xml" in names)
                val dex=names.count{it.matches(Regex("classes[0-9]*[.]dex"))}
                val deep=Inventory().scan(zip,names)
                val left=dex-deep.getInt("dexRead")
                modules.put(JSONObject().put("module",file.name.take(128)).put("files",names.size)
                    .put("resources",names.count{it.startsWith("res/") && !it.endsWith("/")})
                    .put("native",names.count{it.startsWith("lib/") && it.endsWith(".so")})
                    .put("dex",dex).put("deep",deep))
                missed+=left
                read++
            }
        }catch(_:Exception){continue}
    }
    return JSONObject().put("items",modules).put("read",read).put("unreadDex",missed).put("total",paths.size)
}

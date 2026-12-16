package pt.readroid.studio

import java.nio.*
import java.util.zip.ZipFile
import org.json.*

class Inventory {
    private val groups=mutableMapOf<String,Int>()
    private val screens=linkedSetOf<String>()
    private val tech=linkedSetOf<String>()
    private val prefixes=mapOf("androidx.compose." to "Compose","androidx.room." to "Room","androidx.navigation." to "Navigation","retrofit2." to "Retrofit","okhttp3." to "OkHttp","kotlinx.coroutines." to "Coroutines","com.facebook.react." to "React Native","io.flutter." to "Flutter","cafe.adriel.voyager." to "Voyager","com.unity3d." to "Unity","com.getcapacitor." to "Capacitor","androidx.datastore." to "DataStore")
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
        repeat(nc){ i->
            val t=b.getInt(classes+i*32);require(t in 0 until nt)
            val s=b.getInt(types+t*4);require(s in 0 until ns)
            var p=b.getInt(strings+s*4);require(p in data.indices)
            var skip=0
            while(data[p++]<0){require(++skip<5)}
            val start=p
            while(p<data.size && p-start<320 && data[p].toInt()!=0)p++
            if(p<data.size && data[p].toInt()==0 && p-start>2 && data[start].toInt()==76)
                names.add(String(data,start+1,p-start-2,Charsets.UTF_8).replace('/','.'))
        }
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
        return JSONObject().put("classes",count).put("methodIds",methods).put("dexRead",read)
            .put("frameworks",JSONArray(tech.toList())).put("candidates",JSONArray(screens.toList()))
            .put("packages",JSONArray(groups.entries.sortedByDescending{it.value}.take(25).map{it.key+" · "+it.value}))
            .put("abis",JSONArray(names.filter{it.startsWith("lib/") && it.endsWith(".so")}.map{it.split('/')[1].take(32)}.distinct().take(20)))
    }
}

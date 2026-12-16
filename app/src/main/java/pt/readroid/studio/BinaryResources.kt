package pt.readroid.studio

import java.nio.*
import java.io.ByteArrayOutputStream

fun ByteArray.le()=ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
fun ByteBuffer.u16(p:Int)=getShort(p).toInt() and 65535
fun number(n:Int)=ByteArray(4).apply{le().putInt(n)}
private class Pool(val src:ByteArray){
    val b=src.le()
    val at=b.u16(2)
    val size=b.getInt(at+4)
    val head=b.u16(at+2)
    val count=b.getInt(at+8)
    val styles=b.getInt(at+12)
    val flags=b.getInt(at+16)
    val utf8=flags and 256 !=0
    val data=b.getInt(at+20)
    val styleAt=b.getInt(at+24)
    val end=if(styleAt==0)size else styleAt
    val extra=ByteArrayOutputStream()
    val added=mutableListOf<Int>()
    val offsets=mutableMapOf<Int,Int>()
    init{
        require(b.u16(at)==1 && head==28 && count in 1..300000 && styles in 0..count && data>=head+4*(count+styles) && data<=end && end<=size && size<=src.size-at)
    }
    fun get(i:Int):String{
        if(i<0)return ""
        require(i<count)
        var p=at+data+b.getInt(at+head+4*i)
        require(p in at+data until at+end)
        fun len():Int{
            if(utf8){
                val x=b.get(p++).toInt() and 255
                return if(x<128)x else (x and 127)*256+(b.get(p++).toInt() and 255)
            }
            val x=b.u16(p);p+=2
            return if(x<32768)x else (x and 32767)*65536+b.u16(p).also{p+=2}
        }
        val chars=len()
        if(chars !in 0..512)return ""
        val bytes=if(utf8)len() else chars*2
        require(p+bytes<=at+end)
        return String(src,p,bytes,if(utf8)Charsets.UTF_8 else Charsets.UTF_16LE)
    }
    fun write(s:String):Int{
        val start=end-data+extra.size()
        require(s.length<=512 && extra.size()<2000000)
        val raw=s.toByteArray(if(utf8)Charsets.UTF_8 else Charsets.UTF_16LE)
        fun put(n:Int){
            if(utf8){if(n>=128)extra.write(128 or (n shr 8));extra.write(n)}
            else{extra.write(n);extra.write(n shr 8)}
        }
        put(s.length);if(utf8)put(raw.size)
        extra.write(raw);put(0)
        return start
    }
    fun add(s:String):Int{added.add(write(s));return count+added.size-1}
    fun replace(i:Int,s:String){
        require(i>=styles || b.getInt(at+head+4*(count+i))==-1){"Texto com formatação não suportada."}
        offsets[i]=write(s)
    }
    fun build():ByteArray{
        while(extra.size()%4!=0)extra.write(0)
        val indexEnd=at+head+count*4
        val out=ByteArrayOutputStream()
        out.write(src,0,indexEnd)
        added.forEach{out.write(number(it))}
        out.write(src,indexEnd,at+end-indexEnd)
        out.write(extra.toByteArray())
        out.write(src,at+end,src.size-at-end)
        val result=out.toByteArray()
        val r=result.le()
        r.putInt(4,result.size);r.putInt(at+4,size+result.size-src.size)
        r.putInt(at+8,count+added.size);r.putInt(at+16,flags and 1.inv())
        r.putInt(at+20,data+4*added.size)
        if(styleAt!=0)r.putInt(at+24,styleAt+result.size-src.size)
        offsets.forEach{(i,o)->r.putInt(at+head+4*i,o)}
        return result
    }
}

fun patchManifest(raw:ByteArray,old:String,dest:String,label:String):ByteArray{
    val pool=Pool(raw)
    val b=pool.b
    var p=pool.at+pool.size
    var changed=false
    var title=false
    while(p<raw.size){
        val size=b.getInt(p+4)
        require(size>=8 && size<=raw.size-p)
        if(b.u16(p)==0x102){
            val node=pool.get(b.getInt(p+20))
            val start=p+16+b.u16(p+24)
            val stride=b.u16(p+26)
            val count=b.u16(p+28)
            require(stride>=20 && start.toLong()+stride.toLong()*count<=p+size)
            repeat(count){i->
                val a=start+i*stride
                val key=pool.get(b.getInt(a+4))
                val value=if(b.get(a+15).toInt()==3)pool.get(b.getInt(a+16)) else ""
                fun set(s:String){
                    val k=pool.add(s)
                    b.putInt(a+8,k);b.put(a+15,3.toByte());b.putInt(a+16,k)
                }
                when{
                    node=="manifest" && key=="package"->{require(value==old);set(dest);changed=true}
                    node=="manifest" && key in listOf("split","sharedUserId")->error("Pacote dividido ou com identidade partilhada.")
                    key=="label" && node in listOf("application","activity","activity-alias")->{
                        if(node=="application"){set(label);title=true}
                    }
                    key in listOf("name","targetActivity","parentActivityName") && node in listOf("application","activity","activity-alias","service","receiver","provider") && value.isNotBlank()->{
                        if(value.startsWith("."))set(old+value) else if(!value.contains('.'))set(old+"."+value)
                    }
                    node=="provider" && key=="authorities" && value.isNotEmpty()->set(value.split(';').joinToString(";"){if(it.startsWith(old+"."))dest+it.removePrefix(old) else it+"."+dest})
                    (key=="permission" || (key=="name" && node in listOf("permission","uses-permission"))) && value.startsWith(old+".")->set(dest+value.removePrefix(old))
                }
            }
        }
        p+=size
    }
    require(changed && title){"Manifesto sem nome de aplicação editável."}
    return pool.build()
}
fun patchText(raw:ByteArray,from:String,to:String):ByteArray{
    val pool=Pool(raw)
    var found=false
    for(i in 0 until pool.count)if(pool.get(i)==from){pool.replace(i,to);found=true}
    require(found){"Texto não encontrado em resources.arsc. Pode estar em Compose ou no código."}
    return pool.build()
}

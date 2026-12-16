package pt.readroid.studio

import android.content.res.Resources
import org.json.*
import org.xmlpull.v1.XmlPullParser

fun readViews(res:Resources,pkg:String,names:Set<String>):JSONArray{
    val all=JSONArray()
    val ns="http://schemas.android.com/apk/res/android"
    val files=names.filter{it.startsWith("res/layout") && it.endsWith(".xml")}
        .map{it.substringAfterLast('/').removeSuffix(".xml")}.distinct()
        .sortedBy{if(it.startsWith("activity")||it.startsWith("fragment"))0 else 1}
    for(file in files.take(160)){
        if(all.length()>=24)break
        try{
            val id=res.getIdentifier(file,"layout",pkg)
            if(id==0)continue
            val rows=JSONArray()
            res.getLayout(id).use{p->
                var nodes=0
                while(p.next()!=XmlPullParser.END_DOCUMENT && ++nodes<600 && rows.length()<50){
                    if(p.eventType!=XmlPullParser.START_TAG)continue
                    val tag=p.name.substringAfterLast('.')
                    fun label(key:String):String{
                        val rid=p.getAttributeResourceValue(ns,key,0)
                        return (if(rid!=0)runCatching{res.getString(rid)}.getOrDefault("") else p.getAttributeValue(ns,key).orEmpty()).take(160)
                    }
                    val text=label("text").ifBlank{label("hint")}.ifBlank{label("contentDescription")}
                    if(text.isBlank() || text.startsWith("?") || text.startsWith("@"))continue
                    val kind=when{
                        tag.contains("Switch") || tag.endsWith("CheckBox")->"check"
                        tag.endsWith("Button")->"button"
                        tag.endsWith("TextView")->"label"
                        else->continue
                    }
                    rows.put(JSONObject().put("kind",kind).put("text",text))
                }
            }
            if(rows.length()>0)all.put(JSONObject().put("layout",file.take(96)).put("rows",rows))
        }catch(_:Exception){continue}
    }
    return all
}

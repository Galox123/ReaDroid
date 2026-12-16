package pt.readroid.studio

import java.io.File
import java.util.zip.*
import org.junit.Test
import org.junit.Assert.*

class ModulesTest{
    @Test fun splitCoverage(){
        val tmp=File.createTempFile("split",".apk")
        try{
            ZipOutputStream(tmp.outputStream()).use{zip->
                for(n in listOf("AndroidManifest.xml","res/drawable/icon.xml","lib/x86_64/libsample.so","classes.dex")){
                    zip.putNextEntry(ZipEntry(n));zip.write(byteArrayOf(1,2,3));zip.closeEntry()
                }
            }
            val result=inspectModules(listOf(tmp.path,tmp.path+".missing"))
            assertEquals(2,result.getInt("total"))
            assertEquals(1,result.getInt("read"))
            assertEquals(1,result.getInt("unreadDex"))
            val m=result.getJSONArray("items").getJSONObject(0)
            assertEquals(1,m.getInt("resources"))
            assertEquals(1,m.getInt("native"))
        }finally{tmp.delete()}
    }
}

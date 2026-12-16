package pt.readroid.studio
import org.json.*

fun projectFiles(j:JSONObject):Map<String,String>{
    val hash=j.getString("sha256")
    require(hash.matches(Regex("[0-9a-f]{64}")))
    val pkg="pt.readroid.preview.p"+hash.take(12)
    val d=j.getJSONObject("deep")
    val spec=JSONObject().put("sourceSHA256",hash).put("name",j.getString("name"))
        .put("views",j.optJSONArray("views")?:JSONArray()).put("activities",j.getJSONArray("activities"))
        .put("candidates",d.getJSONArray("candidates")).put("parents",d.optJSONArray("parents")?:JSONArray())
    val src="""package $pkg;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import android.view.*;
import org.json.*;
import java.io.*;
public class MainActivity extends Activity {
    JSONObject spec;
    LinearLayout box;
    int page=-1;
    public void onCreate(Bundle state){
        super.onCreate(state);
        try(InputStream in=getAssets().open("screens.json")){
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            byte[] buf=new byte[8192]; int n;
            while((n=in.read(buf))!=-1)data.write(buf,0,n);
            spec=new JSONObject(data.toString("UTF-8"));
            render(state==null?-1:state.getInt("page",-1));
        }catch(Exception e){TextView t=new TextView(this); t.setText("Verifica screens.json"); setContentView(t);}
    }
    void label(String s){TextView t=new TextView(this);t.setTextSize(18);t.setPadding(0,18,0,18);t.setText(s);box.addView(t);}
    void button(String s,int dest){Button b=new Button(this);b.setText(s);b.setAllCaps(false);box.addView(b);
        b.setOnClickListener(v->{if(dest>=-1)render(dest);else Toast.makeText(this,"Ação por implementar",Toast.LENGTH_SHORT).show();});}
    void render(int index){
        page=index;
        ScrollView root=new ScrollView(this);
        box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(40,100,40,120);root.addView(box);setContentView(root);
        JSONArray views=spec.optJSONArray("views");
        if(index<0){
            label(spec.optString("name")+" · Pré-visualização");
            for(int i=0;i<views.length();i++)button(views.optJSONObject(i).optString("layout"),i);
            if(views.length()==0)label("Sem controlos XML recuperáveis.");
            label("Candidatos por nome");
            JSONArray list=spec.optJSONArray("candidates");
            for(int i=0;i<list.length();i++)label(list.optString(i));
            return;
        }
        button("Voltar ao índice",-1);
        JSONArray rows=views.optJSONObject(index).optJSONArray("rows");
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);String s=row.optString("text");
            switch(row.optString("kind")){
                case "button":button(s,row.optInt("target",-2));break;
                case "check":
                    String key=index+"_"+i;
                    CheckBox c=new CheckBox(this);c.setText(s);
                    c.setChecked(getPreferences(0).getBoolean(key,false));
                    c.setOnCheckedChangeListener((v,on)->getPreferences(0).edit().putBoolean(key,on).apply());
                    box.addView(c);break;
                default:label(s);
            }
        }
    }
    protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putInt("page",page);}
    public void onBackPressed(){if(page>=0)render(-1);else super.onBackPressed();}
}"""
    return mapOf(
        "settings.gradle" to "pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }\ndependencyResolutionManagement { repositories { google(); mavenCentral() } }\nrootProject.name='ReaDroidPreview'\ninclude ':app'\n",
        "app/build.gradle" to """plugins { id 'com.android.application' version '8.9.1' }
android {
 namespace '$pkg'
 compileSdk 35
 defaultConfig {
  applicationId '$pkg'
  minSdk 29
  targetSdk 35
  versionCode 1
  versionName '1'
 }
}""",
        "app/src/main/AndroidManifest.xml" to """<manifest xmlns:android="http://schemas.android.com/apk/res/android"><application android:label="ReaDroid Preview" android:allowBackup="false" android:theme="@android:style/Theme.Material.Light.NoActionBar"><activity android:name=".MainActivity" android:exported="true"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity></application></manifest>""",
        "app/src/main/java/"+pkg.replace('.','/')+"/MainActivity.java" to src,
        "app/src/main/assets/screens.json" to spec.toString(2),
        "LEIA-ME.txt" to """Pré-visualização editável. JDK 17, SDK 35, Gradle 8.11.1. Executa gradle assembleDebug.
Edita screens.json. O campo target de um botão aponta para o índice do layout a abrir, começando em zero.
O índice é criado pelo ReaDroid. A ordem, o estilo, a navegação original, a lógica, os serviços e o conteúdo Compose não foram recuperados.
Inspeção limitada a 160 nomes de layouts, 24 layouts com texto e 50 elementos por layout. Pode incluir bibliotecas.
Apenas usa recursos que tens autorização para reproduzir.
"""+facts(j))
}

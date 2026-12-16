package pt.readroid.studio

import android.os.Bundle
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import org.json.JSONObject

class Workspace(app:android.app.Application):AndroidViewModel(app) {
    val engine=Engine(app)
    var page by mutableStateOf("Início")
    var current by mutableStateOf<JSONObject?>(null)
    var projects by mutableStateOf<List<JSONObject>>(emptyList())
    var apps by mutableStateOf<List<Pair<String,String>>>(emptyList())
    var dark by mutableStateOf(engine.prefs.getBoolean("dark",true))
    var busy by mutableStateOf("")
    var message by mutableStateOf("")
    var active by mutableStateOf(engine.provider)
    var configured by mutableStateOf(engine.has(active))
    var origin="Projetos"
    init { run("A abrir projetos",{engine.projects()}) { projects=it } }
    fun <T> run(label:String,action:()->T,done:(T)->Unit){
        if(busy!="")return
        busy=label;message=""
        viewModelScope.launch {
            try { val value=withContext(Dispatchers.IO){action()}; done(value) }
            catch(e:Exception) {
                message=when(e){
                    is java.util.zip.ZipException -> "Não foi possível ler o APK. Verifica o formato do ficheiro."
                    is java.net.SocketTimeoutException -> "O serviço demorou demasiado a responder."
                    is SecurityException -> "O Android não autorizou o acesso. Seleciona o ficheiro em Importar APK."
                    is java.io.IOException -> "Falha de ligação ou leitura. Verifica a origem e tenta novamente."
                    is IllegalArgumentException,is IllegalStateException -> e.message?.take(160) ?: "Dados inválidos."
                    else -> "Não foi possível completar a operação ("+e.javaClass.simpleName+")."
                }
            } finally {busy=""}
        }
    }
    fun go(dest:String){ page=dest;message="" }
    fun open(j:JSONObject){origin=page;current=j;go("Análise")}
    fun inspect(uri:Uri?=null,pkg:String?=null){
        run("A analisar o APK localmente",{engine.inspect(uri,pkg)}) { j ->
            projects=listOf(j)+projects.filter { it.optString("sha256")!=j.optString("sha256") }
            open(j)
        }
    }
    fun update(j:JSONObject,ai:Boolean,note:String="",more:Boolean=false){
        run(if(ai)"A consultar $active" else "A guardar notas",{
            val copy=JSONObject(j.toString())
            if(ai){
                val a=engine.ask(j,more)
                val result=(if(more)j.optString("ai")+"\n" else "")+a.body
                copy.put("ai",result).put("partial",a.partial).put("reason",a.reason).put("author",active+" · "+engine.model(active))
            } else copy.put("notes",note)
            engine.save(copy);copy
        }) { v -> current=v;projects=listOf(v)+projects.filter { it!==j };message=if(ai && v.optBoolean("partial"))"Texto parcial guardado · "+v.optString("reason") else if(ai)"Interpretação guardada" else "Notas guardadas" }
    }
}
class MainActivity:ComponentActivity(){
    private val vm:Workspace by viewModels()
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark=vm.dark
            val colors=if(dark) darkColorScheme(background=Color(0xff0c101b),surface=Color(0xff151b2a),surfaceVariant=Color(0xff212a3c),onSurface=Color(0xfff0f3ff),onSurfaceVariant=Color(0xffabb6cd),primary=Color(0xffaeb9ff),outlineVariant=Color(0xff2a354a))
                else lightColorScheme(background=Color(0xfff4f6fb),surface=Color.White,surfaceVariant=Color(0xffe6ebf7),onSurface=Color(0xff151b31),onSurfaceVariant=Color(0xff53617b),primary=Color(0xff4650c6),outlineVariant=Color(0xffdce2f1))
            SideEffect { androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply {
                isAppearanceLightStatusBars=!dark;isAppearanceLightNavigationBars=!dark
            }}
            MaterialTheme(colorScheme=colors){ Studio(vm) }
        }
    }
}

val colors: ColorScheme @Composable get()=MaterialTheme.colorScheme
@Composable fun Title(s:String){ Text(s,fontSize=22.sp,fontWeight=FontWeight.Bold,letterSpacing=(-0.5).sp) }
@Composable fun Small(s:String){Text(s,color=colors.onSurfaceVariant,fontSize=14.sp,lineHeight=20.sp)}
@Composable fun Panel(content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
}
@Composable fun Action(label:String,click:()->Unit){
    Button(onClick=click,modifier=Modifier.fillMaxWidth().heightIn(min=50.dp),shape=RoundedCornerShape(15.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xff515ee2),contentColor=Color.White)){
        Text(label,fontWeight=FontWeight.SemiBold)
    }
}
@Composable fun Item(name:String,detail:String,click:()->Unit){
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).clickable(onClick=click).padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp)){
        Box(Modifier.size(42.dp).background(colors.surfaceVariant,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){Text(name.take(1).uppercase(),fontWeight=FontWeight.Bold,color=colors.primary,fontSize=19.sp)}
        Column(Modifier.weight(1f)){Text(name,fontWeight=FontWeight.SemiBold,maxLines=2);Small(detail)}
        Text("›",fontSize=24.sp,color=colors.primary)
    }
}
@Composable fun Studio(v:Workspace){
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri-> if(uri!=null)v.inspect(uri)}
    val tabs=listOf("Início","Projetos","Definições")
    val page=v.page
    val isRoot=page in tabs
    val back={v.go(if(page=="Análise")v.origin else "Início")}
    BackHandler(enabled=page!="Início" || v.busy!=""){if(v.busy=="")back()}
    Surface(color=colors.background,contentColor=colors.onSurface,modifier=Modifier.fillMaxSize()){
        Column(Modifier.safeDrawingPadding().imePadding()){
            Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                if(!isRoot) TextButton(onClick=back){ Text("‹ Voltar") }
                else Image(painterResource(R.drawable.mark),null,Modifier.size(35.dp))
                Text(if(isRoot)"ReaDroid" else page,fontWeight=FontWeight.Bold,fontSize=22.sp,letterSpacing=(-0.7).sp,modifier=Modifier.weight(1f))
                if(isRoot)Text("4.0  A04",color=colors.primary,fontSize=11.sp,fontWeight=FontWeight.Bold,letterSpacing=1.sp)
            }
            if(v.message.isNotEmpty())Row(Modifier.fillMaxWidth().background(colors.surfaceVariant).padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){
                Text(v.message,Modifier.weight(1f),fontSize=14.sp); TextButton(onClick={v.message=""}){Text("OK")}
            }
            Box(Modifier.weight(1f)){key(page){
                val padding=PaddingValues(start=20.dp,end=20.dp,top=10.dp,bottom=28.dp)
                when(page){
                    "Início","Projetos"->{
                        var query by remember { mutableStateOf("") }
                        LazyColumn(contentPadding=padding,verticalArrangement=Arrangement.spacedBy(12.dp),modifier=Modifier.fillMaxSize()){
                            if(page=="Início"){
                                item {
                                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(Color(0xff3446bb),Color(0xff6452da),Color(0xff5237a9)))).padding(22.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                                        Text("Copiar aplicação",fontSize=27.sp,fontWeight=FontWeight.Bold,letterSpacing=(-0.8).sp,color=Color.White)
                                        Text("Importa um APK ou escolhe uma aplicação instalada para criar uma versão personalizada.",fontSize=15.sp,color=Color(0xffe4e6ff),lineHeight=21.sp)
                                        Button(onClick={ picker.launch(arrayOf("*/*")) },modifier=Modifier.fillMaxWidth().height(50.dp),shape=RoundedCornerShape(14.dp),colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color(0xff343da4))){Text("Importar APK",fontWeight=FontWeight.Bold)}
                                    }
                                }
                                item { Item("Aplicações instaladas","Escolher uma aplicação visível no Android"){
                                    v.run("A procurar aplicações",{v.engine.installed()}){v.apps=it;v.go("Instaladas")}
                                }}
                                item {Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Projetos recentes",Modifier.weight(1f),fontSize=19.sp,fontWeight=FontWeight.Bold);TextButton(onClick={v.go("Projetos")}){Text("Ver todos")}}}
                            }else{
                                item {Title("Os meus projetos")}
                                item {OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text("Pesquisar projetos")},singleLine=true)}
                            }
                            val selected=if(page=="Início")v.projects.take(4) else v.projects.filter { (it.optString("name")+it.optString("package")).contains(query,true) }
                            if(selected.isEmpty())item { Panel { Small(if(query!="")"Sem resultados." else "Ainda sem projetos. A primeira análise fica guardada aqui.") } }
                            items(selected){ j-> Item(j.getString("name"),j.getString("package")){v.open(j)} }
                        }
                    }
                    "Instaladas"->{
                        var query by remember { mutableStateOf("") }
                        LazyColumn(Modifier.fillMaxSize(),contentPadding=padding,verticalArrangement=Arrangement.spacedBy(10.dp)){
                            item {OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text("Pesquisar aplicações")},singleLine=true)}
                            item { Small("Analisa apenas aplicações autorizadas. Os módulos acessíveis são lidos separadamente.") }
                            items(v.apps.filter { (it.first+it.second).contains(query,true) }){ (name,id)-> Item(name,id){v.inspect(pkg=id)} }
                        }
                    }
                    "Definições"-> Settings(v)
                    "Análise"->v.current?.let { Details(v,it) }
                }
            }}
            if(isRoot){
                HorizontalDivider(color=colors.outlineVariant)
                Row(Modifier.background(colors.surface).fillMaxWidth().padding(8.dp)){
                    tabs.forEach { tab->
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if(tab==page)colors.surfaceVariant else Color.Transparent).clickable{v.go(tab)}.heightIn(min=48.dp),contentAlignment=Alignment.Center){
                            Text(tab,fontSize=14.sp,color=if(tab==page)colors.primary else colors.onSurfaceVariant,fontWeight=FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        if(v.busy!="") androidx.compose.ui.window.Dialog(onDismissRequest={}){ Panel { Text(v.busy);LinearProgressIndicator(Modifier.fillMaxWidth()) } }
    }
}
@Composable fun Details(v:Workspace,j:JSONObject){
    var confirm by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf(j.optString("notes")) }
    var tab by remember {mutableStateOf("Editar")}
    val scroll=rememberScrollState()
    LaunchedEffect(tab){scroll.scrollTo(0)}
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        Title(j.getString("name"))
        Small(j.getString("package")+"  ·  "+j.getString("version"))
        Text(j.getString("scope"),color=colors.primary,fontWeight=FontWeight.SemiBold)
        Action("Exportar relatório"){v.run("A verificar a cópia",{v.engine.export(j)}){v.message=it}}
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())){
            listOf("Editar","Copiar","Motor","Manifesto","IA","Resumo","Notas").forEach { s-> Text(s,Modifier.clip(RoundedCornerShape(12.dp)).background(if(tab==s)colors.surfaceVariant else Color.Transparent).clickable{tab=s}.padding(horizontal=8.dp,vertical=14.dp),color=if(tab==s)colors.primary else colors.onSurfaceVariant,fontSize=14.sp) }
        }
        when(tab){
            "Editar"->Editor(v,j)
            "Copiar"->CopyPanel(v,j)
            "Resumo"->{
                Panel {
                    if(j.optInt("splits")>0)Small("Resumo do APK base · módulos no Motor")
                    val fields=listOf("Tamanho" to ("%.2f MB".format(j.getLong("size")/1000000.0)),"Ficheiros DEX" to j.getString("dex"),"Recursos" to j.getString("resources"),"Layouts XML" to j.getString("layouts"),"Bibliotecas nativas" to j.getString("native"),"Atividades" to j.getJSONArray("activities").length().toString(),"Permissões" to j.getJSONArray("permissions").length().toString())
                    fields.forEach { (k,value)->Row{Small(k);Spacer(Modifier.weight(1f));Text(value,fontWeight=FontWeight.Bold)}}
                }
                Panel { Text("SHA-256");Small(j.getString("sha256")) }
                TextButton(onClick={confirm="delete"}){Text("Eliminar projeto",color=colors.error)}
            }
            "Motor"->DeepView(j)
            "Manifesto"->{
                Panel{Text("Componentes");Small("Serviços · "+j.optInt("services")+"     Recetores · "+j.optInt("receivers")+"     Fornecedores · "+j.optInt("providers"))}
                for((id,title) in listOf("permissions" to "Permissões","activities" to "Atividades")){
                    val a=j.getJSONArray(id)
                    Panel {Text(title,fontWeight=FontWeight.Bold); Small(if(a.length()==0)"Nenhuma" else (0 until minOf(a.length(),100)).joinToString("\n\n"){a.getString(it)});if(a.length()>100)Small("Lista completa no relatório.") }
                }
            }
            "Notas"->Panel{OutlinedTextField(notes,{notes=it.take(8000)},Modifier.fillMaxWidth(),label={Text("Notas do projeto")},minLines=4);Action("Guardar notas"){v.update(j,false,notes)}}
            "IA"->Panel{
                Title(v.active)
                Small(v.engine.model(v.active))
                Small("Os factos vêm do APK. A IA apenas ordena testes permitidos.")
                Small("Envia contagens e tecnologias detetadas. O APK, os nomes das classes e as notas ficam locais.")
                if(v.configured){
                    if(j.optBoolean("partial") && j.optString("author")==v.active+" · "+v.engine.model(v.active) && j.optString("ai").length<64000 && j.optString("reason")!="content_filter")
                        Action("Continuar resposta"){confirm="more"}
                    Action("Rever envio"){confirm="ai"}
                } else Action("Configurar IA"){v.go("Definições")}
                if(j.optString("ai").isBlank())Small(facts(j))
                if(j.optString("ai").isNotBlank()){
                    Small(j.optString("author")+" · "+if(j.optBoolean("partial"))"Parcial · "+j.optString("reason") else "Guardada")
                    androidx.compose.foundation.text.selection.SelectionContainer {Text(j.getString("ai"))}
                }
            }
        }
    }
    if(confirm!="")AlertDialog(onDismissRequest={confirm=""},title={Text(if(confirm!="delete")"Enviar para "+v.active+"?" else "Eliminar projeto?")},text={
        Column(Modifier.verticalScroll(rememberScrollState())){
            if(confirm!="delete"){
                Small(v.engine.endpoint(v.active))
                Text(JSONObject(v.engine.brief(j)).toString(2))
                if(confirm=="more")Text("Inclui também o fim da resposta anterior (até 3000 caracteres).")
            }else Text("Os resultados e notas locais serão removidos. O APK original fica intacto.")
        }
    },dismissButton={TextButton(onClick={confirm=""}){Text("Cancelar")}},confirmButton={TextButton(onClick={
        if(confirm!="delete")v.update(j,true,more=confirm=="more") else v.run("A eliminar",{v.engine.delete(j)}){v.projects=v.projects.filter { it!==j };v.current=null;v.go("Projetos")}
        confirm=""
    }){Text(if(confirm!="delete")"Enviar" else "Eliminar")}})
}
@Composable fun DeepView(j:JSONObject){
    val d=j.optJSONObject("deep")
    if(d==null){Small("Volta a analisar a aplicação para criar o índice DEX.");return}
    Panel{
        Title("Índice DEX")
        Text("Classes · "+d.optInt("classes")+"   /   Métodos referenciados · "+d.optInt("methodIds"))
        Small("DEX lidos · "+d.optInt("dexRead")+" de "+j.optInt("dex")+"\nSDK mínimo "+j.optInt("minSdk")+" · alvo "+j.optInt("targetSdk")+" · módulos adicionais detetados "+j.optInt("splits"))
        Small("Análise estática do APK base. Os nomes são indícios e podem incluir bibliotecas. Contagens de métodos por DEX podem repetir referências.")
    }
    val mod=j.optJSONObject("modules")
    if(mod!=null && mod.optInt("total")>0)Panel{
        Title("Módulos adicionais")
        Small("Lidos "+mod.optInt("read")+" de "+mod.optInt("total")+" · DEX ignorados nos módulos "+mod.optInt("unreadDex"))
        val items=mod.getJSONArray("items")
        for(i in 0 until items.length()){
            val m=items.getJSONObject(i)
            val index=m.getJSONObject("deep")
            Text(m.getString("module"))
            Small("Recursos "+m.optInt("resources")+" · bibliotecas "+m.optInt("native")+" · classes "+index.optInt("classes")+" · DEX "+index.optInt("dexRead")+"/"+m.optInt("dex"))
        }
    }
    var q by remember{mutableStateOf("")}
    OutlinedTextField(q,{q=it},Modifier.fillMaxWidth(),label={Text("Filtrar índice")},singleLine=true)
    for((k,label) in listOf("frameworks" to "Tecnologias presentes","parents" to "Classes e superclasses","candidates" to "Possíveis ecrãs · até 120","packages" to "Pacotes por classes · top 25","abis" to "Arquiteturas nativas")){
        val a=d.getJSONArray(k)
        val rows=(0 until a.length()).map{a.getString(it)}.filter{it.contains(q,true)}
        Panel{Text(label,fontWeight=FontWeight.Bold);Small(rows.joinToString("\n\n").ifBlank{"Sem resultados."})}
    }
}
@Composable fun Settings(v:Workspace){
    val e=v.engine
    var p by remember{mutableStateOf(v.active)}
    var show by remember{mutableStateOf(false)}
    var remove by remember{mutableStateOf(false)}
    var model by remember(p){mutableStateOf(e.model(p))}
    var url by remember(p){mutableStateOf(e.endpoint(p))}
    var token by remember(p){mutableStateOf("")}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        Panel { Row(verticalAlignment=Alignment.CenterVertically){Text("Tema escuro",Modifier.weight(1f));Switch(v.dark,{v.dark=it;e.prefs.edit().putBoolean("dark",it).apply()})} }
        Panel{
            Title("Inteligência artificial")
            Small(if(v.configured)"Ativo · "+v.active else "Análise local · sem IA ativa")
            Box{
                OutlinedButton(onClick={show=true},modifier=Modifier.fillMaxWidth()){Text("Fornecedor · "+p+"  ▾")}
                DropdownMenu(expanded=show,onDismissRequest={show=false}){
                    providers.keys.forEach{item->DropdownMenuItem(text={Text(item)},onClick={p=item;show=false})}
                }
            }
            if(p=="Personalizado"){
                Small("API compatível com Chat Completions e Bearer. Usa apenas um serviço de confiança.")
                OutlinedTextField(url,{url=it},Modifier.fillMaxWidth(),label={Text("URL HTTPS completo")})
            }else Small(url)
            OutlinedTextField(model,{model=it},Modifier.fillMaxWidth(),label={Text("Modelo")},maxLines=3)
            OutlinedTextField(token,{token=it},Modifier.fillMaxWidth(),label={Text("Chave API")},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
            if(e.has(p))Small("Chave cifrada guardada. Deixa em branco para manter.")
            Action("Guardar e ativar"){
                v.run("A guardar",{e.configure(p,model.trim(),url.trim(),token.trim())}){
                    token="";v.active=p;v.configured=true;v.message="Perfil ativo · "+p
                }
            }
            if(v.configured && p==v.active && token.isEmpty() && url==e.endpoint(p) && model==e.model(p)){
                Action("Testar ligação"){
                    v.run("A testar $p",{e.ask()}){v.message=if(it.partial)"Ligação OK · resposta parcial" else "Ligação OK · "+p}
                }
                Small("O teste envia apenas um pedido de resposta OK e pode consumir quota.")
            }
            if(e.has(p))TextButton(onClick={remove=true}){Text("Remover chave")}
        }
        Small("Uma chave por fornecedor, protegida pelo Android Keystore. O modo local funciona sem chave.")
    }
    if(remove)AlertDialog(onDismissRequest={remove=false},title={Text("Remover chave de $p?")},dismissButton={TextButton(onClick={remove=false}){Text("Cancelar")}},confirmButton={TextButton(onClick={
        e.prefs.edit().remove("secret.$p").apply();token="";remove=false
        v.configured=e.has(v.active);v.message="Chave removida · "+p
    }){Text("Remover")}})
}
@Composable fun CopyPanel(v:Workspace,j:JSONObject){
    fun copy(uri:Uri?){
        v.run("A copiar e verificar a integridade",{v.engine.backup(j,uri)}){v.message=it}
    }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){if(it!=null)copy(it)}
    val installed=j.optBoolean("installed")
    val split=j.optInt("splits")>0
    Panel{
        Action(if(split)"Copiar com módulos" else "Copiar APK"){if(installed)copy(null)else pick.launch(arrayOf("*/*"))}
        Small(if(split)"ZIP com base e módulos. Não é um APK único." else "Ficheiro original, com a mesma assinatura. Não cria outra instalação.")
        Small((if(installed)"" else "Volta a selecionar o APK para confirmar a origem. ")+"Sem dados pessoais da instalação. Usa apenas com autorização.")
    }
    Panel{
        Action("Gerar projeto ZIP"){v.run("A criar projeto Android",{v.engine.project(j)}){v.message=it}}
        Small("Layouts com controlos recuperados · "+j.getJSONArray("views").length())
        Small("Pré-visualização editável. Pode incluir layouts de bibliotecas. Navegação, lógica e interfaces Compose por reconstruir.")
    }
}

@Composable fun Editor(v:Workspace,j:JSONObject){
    if(j.optInt("splits")>0 || j.getLong("size")>200000000){
        Panel{Title("Edição indisponível");Small("Esta versão edita APKs únicos até 200 MB. Podes guardar o conjunto original em Copiar.")}
        return
    }
    var name by remember{mutableStateOf(j.getString("name").take(48)+" Cópia")}
    var from by remember{mutableStateOf("")}
    var to by remember{mutableStateOf("")}
    var request by remember{mutableStateOf("")}
    var dialog by remember{mutableStateOf("")}
    val edit=Change(name.trim(),from,to)
    fun build(uri:Uri?){v.run("A gerar, assinar e comparar os DEX",{v.engine.variant(j,uri,edit)}){v.message=it}}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){if(it!=null)build(it)}
    Panel{
        Title("Versão independente")
        OutlinedTextField(name,{name=it.take(60)},Modifier.fillMaxWidth(),label={Text("Nome da nova aplicação")},singleLine=true)
        Action("Rever e criar APK"){dialog="build"}
        Small("A cópia tem dados e assinatura próprios. A abertura, o login e os serviços externos dependem da aplicação.")
    }
    Panel{
        Title("Editar com IA")
        Small("Pede outro nome ou uma substituição literal. Exemplo — muda o nome para Livro e troca Favoritos por Guardados.")
        OutlinedTextField(request,{request=it.take(800)},Modifier.fillMaxWidth(),label={Text("O que queres mudar?")},minLines=2)
        if(v.configured)Action("Pedir proposta a "+v.active){if(request.isBlank())v.message="Escreve o pedido." else dialog="ask"}
        else Action("Configurar IA"){v.go("Definições")}
        Small("Revê os campos antes de criar a cópia. A IA não executa código.")
    }
    Panel{
        Title("Substituição opcional")
        Small("Texto simples da tabela de recursos, em todas as ocorrências exatas. Não altera texto embutido em código.")
        OutlinedTextField(from,{from=it.take(160)},Modifier.fillMaxWidth(),label={Text("Texto original")})
        OutlinedTextField(to,{to=it.take(160)},Modifier.fillMaxWidth(),label={Text("Texto novo")})
        Action("Rever e criar APK"){dialog="build"}
    }
    if(dialog!=""){
        val ask=dialog=="ask"
        AlertDialog(onDismissRequest={dialog=""},title={Text(if(ask)"Enviar pedido?" else "Criar cópia assinada?")},
            text={Column(Modifier.verticalScroll(rememberScrollState())){
                if(ask){
                    Small(v.engine.endpoint(v.active));Text(request);Small("Só o pedido e as instruções do editor serão enviados.")
                }else{
                    Text(j.getString("name")+" → "+name)
                    if(from.isNotEmpty())Text(from+" → "+to)
                    Small(j.getString("package")+".rdcopy")
                    Small("Usa apenas com autorização. Reinstalar a mesma variante pode atualizar uma cópia existente. A chave fica nesta instalação do ReaDroid.")
                    if(!j.optBoolean("installed"))Small("Seleciona novamente o APK original para verificar o SHA-256.")
                }
            }},
            dismissButton={TextButton(onClick={dialog=""}){Text("Cancelar")}},
            confirmButton={TextButton(onClick={
                dialog=""
                if(ask)v.run("A preparar proposta",{proposal(v.engine.ask(instruction=request))}){
                    name=it.label;from=it.from;to=it.to;v.message="Proposta preenchida. Revê as alterações."
                }else if(j.optBoolean("installed"))build(null) else picker.launch(arrayOf("*/*"))
            }){Text(if(ask)"Enviar" else "Criar APK")}})
    }
}

package id.friss.assist

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import android.util.Base64

class MainActivity : Activity() {
    private val blue=0xFF176FE8.toInt()
    private val ink=0xFF172943.toInt()
    private val pale=0xFFF1F6FD.toInt()
    private val prefs by lazy { getSharedPreferences("friss_ai",MODE_PRIVATE) }
    private val worker=Executors.newSingleThreadExecutor()
    private lateinit var messages:LinearLayout
    private lateinit var scroll:ScrollView
    private lateinit var input:EditText
    private val history=JSONArray()
    private var imageUri:Uri?=null

    override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);buildUi();restore()}
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
    private fun bg(c:Int,r:Int)=GradientDrawable().apply{setColor(c);cornerRadius=dp(r).toFloat()}
    private fun text(s:String,size:Float,color:Int,bold:Boolean=false)=TextView(this).apply{text=s;textSize=size;setTextColor(color);typeface=Typeface.create("sans-serif",if(bold)Typeface.BOLD else Typeface.NORMAL)}
    private fun buildUi(){
        window.statusBarColor=Color.WHITE;window.navigationBarColor=Color.WHITE
        window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(Color.WHITE)}
        val head=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;setPadding(dp(18),dp(12),dp(14),dp(12))}
        head.addView(text("F",23f,Color.WHITE,true).apply{gravity=Gravity.CENTER;background=bg(blue,14)},LinearLayout.LayoutParams(dp(42),dp(42)))
        val brand=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(11),0,0,0)}
        brand.addView(text("FRISS AI",17f,ink,true));brand.addView(text("Asisten pribadi lu",11f,0xFF8090A6.toInt()))
        head.addView(brand,LinearLayout.LayoutParams(0,-2,1f))
        head.addView(text("⋯",27f,ink).apply{gravity=Gravity.CENTER;setOnClickListener{settings()}},LinearLayout.LayoutParams(dp(42),dp(42)))
        root.addView(head);root.addView(View(this).apply{setBackgroundColor(0xFFE9EFF7.toInt())},LinearLayout.LayoutParams(-1,dp(1)))
        scroll=ScrollView(this).apply{isFillViewport=true}
        messages=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(18),dp(16),dp(18))}
        scroll.addView(messages);root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val composer=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(12),dp(8),dp(12),dp(12))}
        val actions=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
        actions.addView(text("＋ Gambar",12f,blue,true).apply{setPadding(dp(8),dp(8),dp(8),dp(8));setOnClickListener{pickImage()}})
        actions.addView(text("Assistant melayang",12f,0xFF8090A6.toInt()).apply{gravity=Gravity.RIGHT or Gravity.CENTER_VERTICAL;setOnClickListener{toggleOverlay()}},LinearLayout.LayoutParams(0,-2,1f))
        composer.addView(actions)
        val bar=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;setPadding(dp(10),dp(5),dp(5),dp(5));background=bg(pale,22)}
        input=EditText(this).apply{hint="Tanya apa aja...";textSize=14f;setTextColor(ink);setHintTextColor(0xFF91A0B4.toInt());background=null;minHeight=dp(44);maxLines=5;setPadding(dp(7),dp(8),dp(7),dp(8));imeOptions=EditorInfo.IME_ACTION_SEND;setOnEditorActionListener{_,_,_->sendMessage();true}}
        bar.addView(input,LinearLayout.LayoutParams(0,-2,1f))
        bar.addView(text("↑",23f,Color.WHITE,true).apply{gravity=Gravity.CENTER;background=bg(blue,18);setOnClickListener{sendMessage()}},LinearLayout.LayoutParams(dp(42),dp(42)))
        composer.addView(bar);root.addView(composer);setContentView(root)
    }
    private fun addBubble(role:String,value:String,save:Boolean=true){
        val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=if(role=="user")Gravity.RIGHT else Gravity.LEFT;setPadding(0,dp(5),0,dp(5))}
        val bubble=text(value,14f,if(role=="user")Color.WHITE else ink).apply{setPadding(dp(14),dp(11),dp(14),dp(11));background=bg(if(role=="user")blue else pale,17);maxWidth=(resources.displayMetrics.widthPixels*0.84f).toInt()}
        row.addView(bubble);messages.addView(row);scroll.post{scroll.fullScroll(View.FOCUS_DOWN)}
        if(save){history.put(JSONObject().put("role",role).put("content",value));prefs.edit().putString("history",history.toString()).apply()}
    }
    private fun restore(){try{val a=JSONArray(prefs.getString("history","[]"));for(i in 0 until a.length()){val o=a.getJSONObject(i);val role=o.optString("role");if(role=="user"||role=="assistant"){history.put(o);addBubble(role,o.optString("content"),false)}}}catch(_:Exception){};if(history.length()==0)addBubble("assistant","Hai! Gua FRISS AI. Mau bahas apa hari ini?")}
    private fun sendMessage(){
        val prompt=input.text.toString().trim();if(prompt.isEmpty()&&imageUri==null)return
        if(prefs.getString("api_key","").isNullOrBlank()){settings();Toast.makeText(this,"Atur API key dulu di Pengaturan.",Toast.LENGTH_LONG).show();return}
        input.setText("");addBubble("user",if(prompt.isEmpty())"Tolong analisis gambar ini." else prompt)
        val picked=imageUri;imageUri=null
        val wait=text("FRISS sedang mengetik…",12f,0xFF8090A6.toInt());messages.addView(wait);scroll.post{scroll.fullScroll(View.FOCUS_DOWN)}
        worker.execute{
            try{
                val endpoint=prefs.getString("endpoint","https://enrai.web.id/v1/chat/completions")!!
                val model=prefs.getString("model","Chatgpt")!!
                val list=JSONArray()
                for(i in 0 until history.length()){val o=history.getJSONObject(i);list.put(JSONObject().put("role",o.getString("role")).put("content",o.getString("content")))}
                if(picked!=null){
                    val bytes=contentResolver.openInputStream(picked)!!.use{it.readBytes()}
                    val mime=contentResolver.getType(picked)?: "image/jpeg"
                    val data="data:"+mime+";base64,"+Base64.encodeToString(bytes,Base64.NO_WRAP)
                    val parts=JSONArray().put(JSONObject().put("type","text").put("text",if(prompt.isBlank())"Analisis gambar ini." else prompt))
                        .put(JSONObject().put("type","image_url").put("image_url",JSONObject().put("url",data)))
                    list.getJSONObject(list.length()-1).put("content",parts)
                }
                val payload=JSONObject().put("model",model).put("messages",list).put("stream",false)
                val c=URL(endpoint).openConnection() as HttpURLConnection
                c.requestMethod="POST";c.connectTimeout=25000;c.readTimeout=60000;c.doOutput=true
                c.setRequestProperty("Content-Type","application/json")
                c.setRequestProperty("Authorization","Bearer "+prefs.getString("api_key",""))
                c.outputStream.use{it.write(payload.toString().toByteArray())}
                val stream=if(c.responseCode in 200..299)c.inputStream else c.errorStream
                val raw=stream.bufferedReader().use{it.readText()}
                if(c.responseCode !in 200..299)throw Exception("API "+c.responseCode+": "+raw)
                var answer=JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
                answer=answer.replace(Regex("(?is)</?ifmlthink>.*?(</ifmlthink>|$)"),"").trim()
                runOnUiThread{messages.removeView(wait);addBubble("assistant",answer.ifBlank{"API tidak mengembalikan jawaban."})}
            }catch(e:Exception){runOnUiThread{messages.removeView(wait);addBubble("assistant","Gagal menghubungi AI: "+(e.message?: "Coba lagi."))}}
        }
    }
    private fun pickImage(){startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="image/*";addCategory(Intent.CATEGORY_OPENABLE)},101)}
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(requestCode==101&&resultCode==RESULT_OK){imageUri=data?.data;Toast.makeText(this,if(imageUri!=null)"Gambar dipilih. Tulis pesan lalu kirim." else "Gambar tidak dipilih.",Toast.LENGTH_SHORT).show()}}
    private fun settings(){
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(8),dp(20),0)}
        fun field(h:String,v:String)=EditText(this).apply{hint=h;setText(v);textSize=13f}
        val key=field("API key",prefs.getString("api_key","")?:"").apply{inputType=129}
        val endpoint=field("Endpoint URL",prefs.getString("endpoint","https://enrai.web.id/v1/chat/completions")?:"")
        val model=field("Model",prefs.getString("model","Chatgpt")?:"")
        box.addView(text("API key",12f,ink,true));box.addView(key);box.addView(text("Endpoint",12f,ink,true));box.addView(endpoint);box.addView(text("Model",12f,ink,true));box.addView(model)
        android.app.AlertDialog.Builder(this).setTitle("Pengaturan FRISS AI").setView(box).setNegativeButton("Batal",null).setPositiveButton("Simpan"){_,_->prefs.edit().putString("api_key",key.text.toString().trim()).putString("endpoint",endpoint.text.toString().trim()).putString("model",model.text.toString().trim()).apply();Toast.makeText(this,"Pengaturan disimpan.",Toast.LENGTH_SHORT).show()}.show()
    }
    private fun toggleOverlay(){if(!Settings.canDrawOverlays(this)){startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+packageName)));return};val i=Intent(this,FloatingAssistantService::class.java);if(Build.VERSION.SDK_INT>=26)startForegroundService(i)else startService(i);Toast.makeText(this,"Assistant melayang aktif.",Toast.LENGTH_SHORT).show()}
}
package com.duneglass.tv

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

data class MediaItem(val id: String, val name: String, val year: String, val rating: String, val overview: String, val path: String)

class MainActivity : AppCompatActivity() {
    private val defaultServer = "http://192.168.100.186:8096"
    private val nasIp = "192.168.100.186"
    private lateinit var rvMovies: RecyclerView
    private lateinit var ivBackdrop: ImageView
    private lateinit var tvHeroTitle: TextView
    private lateinit var tvHeroMeta: TextView
    private lateinit var tvHeroOverview: TextView
    private var token = ""
    private var userId = ""
    private var serverUrl = defaultServer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        rvMovies = findViewById(R.id.rvMovies)
        ivBackdrop = findViewById(R.id.ivBackdrop)
        tvHeroTitle = findViewById(R.id.tvHeroTitle)
        tvHeroMeta = findViewById(R.id.tvHeroMeta)
        tvHeroOverview = findViewById(R.id.tvHeroOverview)
        rvMovies.layoutManager = GridLayoutManager(this, 6)

        val sp = getSharedPreferences("dune_cfg", Context.MODE_PRIVATE)
        serverUrl = sp.getString("server", defaultServer) ?: defaultServer
        token = sp.getString("token", "") ?: ""
        userId = sp.getString("userId", "") ?: ""

        findViewById<Button>(R.id.btnConfig).setOnClickListener { showLoginDialog() }
        if (token.isEmpty() || userId.isEmpty()) showLoginDialog() else loadMovies()
    }

    private fun showLoginDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 32, 48, 16) }
        val etServer = EditText(this).apply { setText(serverUrl); hint = "Emby 地址" }
        val etUser = EditText(this).apply { hint = "群晖 Emby 用户名" }
        val etPass = EditText(this).apply { hint = "密码 (无密码可留空)" }
        layout.addView(etServer); layout.addView(etUser); layout.addView(etPass)

        AlertDialog.Builder(this)
            .setTitle("连接群晖 Emby (192.168.100.186)")
            .setView(layout)
            .setPositiveButton("连接") { _, _ ->
                serverUrl = etServer.text.toString().trim().trimEnd('/')
                loginEmby(etUser.text.toString().trim(), etPass.text.toString())
            }
            .setNegativeButton("取消", null).show()
    }

    private fun loginEmby(user: String, pass: String) {
        tvHeroOverview.text = "正在登录 $serverUrl ..."
        thread {
            try {
                val conn = (URL("$serverUrl/emby/Users/AuthenticateByName").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("X-Emby-Authorization", "MediaBrowser Client=\"DuneGlassTV\", Device=\"DunePro2\", DeviceId=\"dune001\", Version=\"1.0\"")
                    doOutput = true
                }
                OutputStreamWriter(conn.outputStream).use { it.write(JSONObject().put("Username", user).put("Pw", pass).toString()) }
                val res = JSONObject(conn.inputStream.bufferedReader().readText())
                token = res.getString("AccessToken")
                userId = res.getJSONObject("User").getString("Id")
                getSharedPreferences("dune_cfg", Context.MODE_PRIVATE).edit()
                    .putString("server", serverUrl).putString("token", token).putString("userId", userId).apply()
                runOnUiThread { loadMovies() }
            } catch (e: Exception) {
                runOnUiThread { tvHeroOverview.text = "登录失败: ${e.message}" }
            }
        }
    }

    private fun loadMovies() {
        tvHeroOverview.text = "正在加载海报墙..."
        thread {
            try {
                val api = "$serverUrl/emby/Users/$userId/Items?IncludeItemTypes=Movie,Series&Recursive=true&Fields=Path,Overview,CommunityRating,ProductionYear&SortBy=DateCreated,SortName&SortOrder=Descending&Limit=300&api_key=$token"
                val arr = JSONObject(URL(api).readText()).getJSONArray("Items")
                val list = mutableListOf<MediaItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(MediaItem(o.getString("Id"), o.optString("Name", "未知"), o.optString("ProductionYear", ""), o.optString("CommunityRating", ""), o.optString("Overview", "暂无简介"), o.optString("Path", "")))
                }
                runOnUiThread {
                    tvHeroOverview.text = "已加载 ${list.size} 部影片，按确认键直接呼出杜恩原生内核播放"
                    rvMovies.adapter = MovieAdapter(list)
                }
            } catch (e: Exception) {
                runOnUiThread { tvHeroOverview.text = "加载失败: ${e.message}" }
            }
        }
    }

    private fun playWithDuneNative(item: MediaItem) {
        var smbPath = item.path
        if (smbPath.startsWith("/volume1/")) smbPath = "smb://$nasIp/" + smbPath.removePrefix("/volume1/")
        else if (smbPath.startsWith("/volume2/")) smbPath = "smb://$nasIp/" + smbPath.removePrefix("/volume2/")
        if (smbPath.isEmpty()) return
        Toast.makeText(this, "拉起杜恩内核: $smbPath", Toast.LENGTH_SHORT).show()
        try {
            startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(smbPath), "video/*")
                setPackage("com.dunehd.shell")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (e: Exception) {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).apply { setDataAndType(Uri.parse(smbPath), "video/*") }, "选择杜恩播放器"))
        }
    }

    inner class MovieAdapter(private val items: List<MediaItem>) : RecyclerView.Adapter<MovieAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val iv: ImageView = v.findViewById(R.id.ivPoster)
            val tv: TextView = v.findViewById(R.id.tvTitle)
        }
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = VH(LayoutInflater.from(p.context).inflate(R.layout.item_movie, p, false))
        override fun getItemCount() = items.size
        override fun onBindViewHolder(h: VH, pos: Int) {
            val m = items[pos]
            h.tv.text = m.name
            Glide.with(this@MainActivity).load("$serverUrl/emby/Items/${m.id}/Images/Primary?maxWidth=400&quality=85").into(h.iv)
            h.itemView.setOnFocusChangeListener { v, hasFocus ->
                v.animate().scaleX(if (hasFocus) 1.08f else 1.0f).scaleY(if (hasFocus) 1.08f else 1.0f).setDuration(150).start()
                if (hasFocus) {
                    tvHeroTitle.text = m.name
                    tvHeroMeta.text = "年份: ${m.year}  |  评分: ${m.rating}  |  直通路径: ${m.path}"
                    tvHeroOverview.text = m.overview
                    Glide.with(this@MainActivity).load("$serverUrl/emby/Items/${m.id}/Images/Backdrop/0?maxWidth=1280&quality=80").into(ivBackdrop)
                }
            }
            h.itemView.setOnClickListener { playWithDuneNative(m) }
        }
    }
}

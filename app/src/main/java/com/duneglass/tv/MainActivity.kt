package com.duneglass.tv
import android.app.*
import android.content.*
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.recyclerview.widget.*
import com.bumptech.glide.Glide
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.*
import kotlin.concurrent.thread
data class MediaItem(val id: String, val name: String, val year: String, val rating: String, val overview: String, val path: String, var played: Boolean, val genres: List<String>)
class MainActivity : Activity() {
    private val defaultServer = "http://192.168.100.186:8096"
    private val nasIp = "192.168.100.186"
    private lateinit var rvMovies: RecyclerView
    private lateinit var ivBackdrop: ImageView
    private lateinit var tvHeroTitle: TextView
    private lateinit var tvHeroMeta: TextView
    private lateinit var tvHeroOverview: TextView
    private lateinit var btnAll: Button
    private lateinit var btnUnwatched: Button
    private lateinit var btnWatched: Button
    private lateinit var btnGenre: Button
    private lateinit var btnYear: Button
    private lateinit var btnSearch: Button
    private var token = ""
    private var userId = ""
    private var serverUrl = defaultServer
    private var allItems = listOf<MediaItem>()
    private var filterMode = "ALL"
    private var selectedGenre = "全部"
    private var selectedYear = "全部"
    private var searchKw = ""
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        rvMovies = findViewById(R.id.rvMovies)
        ivBackdrop = findViewById(R.id.ivBackdrop)
        tvHeroTitle = findViewById(R.id.tvHeroTitle)
        tvHeroMeta = findViewById(R.id.tvHeroMeta)
        tvHeroOverview = findViewById(R.id.tvHeroOverview)
        btnAll = findViewById(R.id.btnAll)
        btnUnwatched = findViewById(R.id.btnUnwatched)
        btnWatched = findViewById(R.id.btnWatched)
        btnGenre = findViewById(R.id.btnGenre)
        btnYear = findViewById(R.id.btnYear)
        btnSearch = findViewById(R.id.btnSearch)
        rvMovies.layoutManager = GridLayoutManager(this, 6)
        val sp = getSharedPreferences("dune_cfg", Context.MODE_PRIVATE)
        serverUrl = sp.getString("server", defaultServer) ?: defaultServer
        token = sp.getString("token", "") ?: ""
        userId = sp.getString("userId", "") ?: ""
        btnAll.setOnClickListener { setFilter("ALL") }
        btnUnwatched.setOnClickListener { setFilter("UNWATCHED") }
        btnWatched.setOnClickListener { setFilter("WATCHED") }
        btnGenre.setOnClickListener { pickGenre() }
        btnYear.setOnClickListener { pickYear() }
        btnSearch.setOnClickListener { askSearch() }
        findViewById<Button>(R.id.btnConfig).setOnClickListener { showLogin() }
        if (token.isEmpty() || userId.isEmpty()) showLogin() else loadMovies()
    }
    private fun pickGenre() {
        val gs = listOf("全部") + allItems.flatMap { it.genres }.distinct().sorted()
        AlertDialog.Builder(this).setTitle("按类型归类").setItems(gs.toTypedArray()) { _, w ->
            selectedGenre = gs[w]; btnGenre.text = "类型: $selectedGenre"; applyFilter()
        }.show()
    }
    private fun pickYear() {
        val ys = listOf("全部") + allItems.map { it.year }.filter { it.isNotEmpty() }.distinct().sortedDescending()
        AlertDialog.Builder(this).setTitle("按年份归类").setItems(ys.toTypedArray()) { _, w ->
            selectedYear = ys[w]; btnYear.text = "年份: $selectedYear"; applyFilter()
        }.show()
    }
    private fun askSearch() {
        val et = EditText(this).apply { setText(searchKw); hint = "输入片名关键词" }
        AlertDialog.Builder(this).setTitle("搜索片库").setView(et).setPositiveButton("确定") { _, _ ->
            searchKw = et.text.toString().trim().lowercase()
            btnSearch.text = if (searchKw.isEmpty()) "搜索" else "搜: $searchKw"
            applyFilter()
        }.setNeutralButton("清空") { _, _ -> searchKw = ""; btnSearch.text = "搜索"; applyFilter() }.show()
    }
    private fun showLogin() {
        val sp = getSharedPreferences("dune_cfg", Context.MODE_PRIVATE)
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF070A10.toInt()); setPadding(100, 40, 100, 40) }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFF161B22.toInt()); setPadding(40, 32, 40, 32) }
        val es = EditText(this).apply { setText(serverUrl); setTextColor(0xFFFFFFFF.toInt()); setBackgroundColor(0xFF21262D.toInt()); setPadding(20,12,20,12) }
        val eu = EditText(this).apply { setText(sp.getString("embyUser", "")); hint = "1. 群晖 Emby 用户名"; setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0x88FFFFFF.toInt()); setBackgroundColor(0xFF21262D.toInt()); setPadding(20,12,20,12) }
        val ep = EditText(this).apply { setText(sp.getString("embyPass", "")); hint = "2. Emby 密码 (无密码留空)"; setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0x88FFFFFF.toInt()); setBackgroundColor(0xFF21262D.toInt()); setPadding(20,12,20,12) }
        val esu = EditText(this).apply { setText(sp.getString("smbUser", "zxj725623")); hint = "3. 群晖 SMB 登录账号"; setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0x88FFFFFF.toInt()); setBackgroundColor(0xFF21262D.toInt()); setPadding(20,12,20,12) }
        val esp = EditText(this).apply { setText(sp.getString("smbPass", "")); hint = "4. 群晖 SMB 登录密码 (必填)"; setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0x88FFFFFF.toInt()); setBackgroundColor(0xFF21262D.toInt()); setPadding(20,12,20,12) }
        val st = TextView(this).apply { setTextColor(0xFF80F8FF.toInt()); setPadding(0,8,0,8) }
        val btn = Button(this).apply { text = "保存并连接"; setBackgroundResource(R.drawable.pill_glass); setTextColor(0xFFFFFFFF.toInt()) }
        box.addView(es); box.addView(eu); box.addView(ep); box.addView(esu); box.addView(esp); box.addView(st); box.addView(btn); root.addView(box); setContentView(root)
        btn.setOnClickListener {
            serverUrl = es.text.toString().trim().trimEnd('/')
            sp.edit().putString("embyUser", eu.text.toString().trim()).putString("embyPass", ep.text.toString()).putString("smbUser", esu.text.toString().trim()).putString("smbPass", esp.text.toString()).apply()
            st.text = "连接中..."; loginEmby(eu.text.toString().trim(), ep.text.toString(), st)
        }
    }
    private fun loginEmby(u: String, p: String, st: TextView) {
        thread {
            try {
                val c = (URL("$serverUrl/emby/Users/AuthenticateByName").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("X-Emby-Authorization", "MediaBrowser Client=DuneGlass, Device=DunePro2, DeviceId=dune01, Version=3.6"); doOutput = true
                }
                OutputStreamWriter(c.outputStream).use { it.write(JSONObject().put("Username", u).put("Pw", p).toString()) }
                val r = JSONObject(c.inputStream.bufferedReader().readText())
                token = r.getString("AccessToken"); userId = r.getJSONObject("User").getString("Id")
                getSharedPreferences("dune_cfg", Context.MODE_PRIVATE).edit().putString("server", serverUrl).putString("token", token).putString("userId", userId).apply()
                runOnUiThread { recreate() }
            } catch (e: Exception) { runOnUiThread { st.text = "失败: ${e.message}" } }
        }
    }
    private fun setFilter(m: String) {
        filterMode = m
        btnAll.alpha = if (m == "ALL") 1f else 0.6f
        btnUnwatched.alpha = if (m == "UNWATCHED") 1f else 0.6f
        btnWatched.alpha = if (m == "WATCHED") 1f else 0.6f
        applyFilter()
    }
    private fun applyFilter() {
        val res = allItems.filter {
            (filterMode == "ALL" || (filterMode == "WATCHED" && it.played) || (filterMode == "UNWATCHED" && !it.played)) &&
            (selectedGenre == "全部" || it.genres.contains(selectedGenre)) &&
            (selectedYear == "全部" || it.year == selectedYear) &&
            (searchKw.isEmpty() || it.name.lowercase().contains(searchKw))
        }
        rvMovies.adapter = MovieAdapter(res)
        if (res.isNotEmpty()) { updateHero(res[0]); rvMovies.postDelayed({ rvMovies.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }, 150) }
        else { tvHeroTitle.text = "未找到匹配影片"; tvHeroMeta.text = "共 0 部"; tvHeroOverview.text = "" }
    }
    private fun updateHero(m: MediaItem) {
        val g = if (m.genres.isNotEmpty()) m.genres.joinToString(" · ") else "电影"
        tvHeroTitle.text = m.name
        tvHeroMeta.text = "${if (m.played) "● 已观看" else "○ 未观看"}   |   ${m.year}年   |   $g   |   ★ ${m.rating}"
        tvHeroOverview.text = m.overview
        Glide.with(this).load("$serverUrl/emby/Items/${m.id}/Images/Backdrop/0?maxWidth=1920&quality=85").into(ivBackdrop)
    }
    private fun loadMovies() {
        thread {
            try {
                val u = "$serverUrl/emby/Users/$userId/Items?IncludeItemTypes=Movie,Series&Recursive=true&Fields=Path,Overview,CommunityRating,ProductionYear,UserData,Genres&SortBy=DateCreated,SortName&SortOrder=Descending&Limit=500&api_key=$token"
                val arr = JSONObject(URL(u).readText()).getJSONArray("Items")
                val list = mutableListOf<MediaItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i); val ga = o.optJSONArray("Genres"); val gl = mutableListOf<String>()
                    if (ga != null) for (j in 0 until ga.length()) gl.add(ga.getString(j))
                    list.add(MediaItem(o.getString("Id"), o.optString("Name", "未知"), o.optString("ProductionYear", ""), o.optString("CommunityRating", ""), o.optString("Overview", ""), o.optString("Path", ""), o.optJSONObject("UserData")?.optBoolean("Played", false) ?: false, gl))
                }
                allItems = list; runOnUiThread { applyFilter() }
            } catch (e: Exception) { runOnUiThread { tvHeroMeta.text = "加载失败: ${e.message}" } }
        }
    }
    private fun playWithDune(item: MediaItem) {
        item.played = true
        thread { try { (URL("$serverUrl/emby/Users/$userId/PlayedItems/${item.id}?api_key=$token").openConnection() as HttpURLConnection).apply { requestMethod = "POST" }.responseCode } catch (_: Exception) {} }
        var rel = item.path
        if (rel.startsWith("/volume1/")) rel = rel.removePrefix("/volume1/")
        else if (rel.startsWith("/volume2/")) rel = rel.removePrefix("/volume2/")
        if (rel.isEmpty()) return
        rel = rel.replace(92.toChar(), 47.toChar()).replace("192.168.100.xxx", nasIp)
        if (rel.startsWith("//$nasIp/")) rel = rel.removePrefix("//$nasIp/")
        else if (rel.startsWith("//")) rel = rel.substringAfter("/").substringAfter("/")
        if (rel.contains("/BDMV")) rel = rel.substringBefore("/BDMV")
        val sp = getSharedPreferences("dune_cfg", Context.MODE_PRIVATE)
        val su = sp.getString("smbUser", "zxj725623") ?: "zxj725623"
        val spw = sp.getString("smbPass", "") ?: ""
        if (spw.isEmpty()) { Toast.makeText(this, "请先点右上角 ⚙设置 填写群晖SMB密码！", Toast.LENGTH_LONG).show(); return }
        val rawSmb = "smb://$su:$spw@$nasIp/$rel"
        val safeUrl = Uri.encode(rawSmb, ":/@")
        Toast.makeText(this, "直通原盘: $rel", Toast.LENGTH_SHORT).show()
        thread {
            try {
                val base = "http" + "://127.0.0.1" + "/cgi-bin/do"
                URL(base + "?cmd=start_file_playback&media_url=" + safeUrl).readText()
                // 等待播放器进入播放状态，随后轮询监测退出动作并自动拉回海报墙
                Thread.sleep(4000)
                while (true) {
                    Thread.sleep(2000)
                    val st = URL(base + "?cmd=status").readText()
                    if (st.contains("navigator") || st.contains("standby") || st.contains("file_playback\" value=\"0\"")) {
                        runOnUiThread {
                            val back = Intent(this@MainActivity, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            startActivity(back)
                        }
                        break
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "起播异常: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }
    inner class MovieAdapter(private val items: List<MediaItem>) : RecyclerView.Adapter<MovieAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) { val iv: ImageView = v.findViewById(R.id.ivPoster); val badge: TextView = v.findViewById(R.id.tvWatched) }
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = VH(LayoutInflater.from(p.context).inflate(R.layout.item_movie, p, false))
        override fun getItemCount() = items.size
        override fun onBindViewHolder(h: VH, pos: Int) {
            val m = items[pos]; h.badge.visibility = if (m.played) View.VISIBLE else View.GONE
Glide.with(this@MainActivity).load("$serverUrl/emby/Items/${m.id}/Images/Primary?maxWidth=450&quality=90").into(h.iv)
            h.itemView.setOnFocusChangeListener { v, f -> v.animate().scaleX(if (f) 1.08f else 1f).scaleY(if (f) 1.08f else 1f).setDuration(150).start(); if (f) updateHero(m) }
            h.itemView.setOnClickListener { playWithDune(m); h.badge.visibility = View.VISIBLE }
        }
    }
}
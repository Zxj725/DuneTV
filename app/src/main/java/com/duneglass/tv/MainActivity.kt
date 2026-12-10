package com.duneglass.tv
import android.app.*
import android.content.*
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.recyclerview.widget.*
import com.bumptech.glide.Glide
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.*
import kotlin.concurrent.thread

data class MediaItem(val id: String, val name: String, val year: String, val rating: String, val overview: String, val path: String, var played: Boolean)

class MainActivity : Activity() {
    private val defaultServer = "http://192.168.100.186:8096"
    private val nasIp = "192.168.100.186"
    private lateinit var rvMovies: RecyclerView
    private lateinit var ivBackdrop: ImageView
    private lateinit var tvHeroTitle: TextView
    private lateinit var tvHeroMeta: TextView
    private lateinit var tvHeroOverview: TextView
    private lateinit var etSearch: EditText
    private lateinit var btnAll: Button
    private lateinit var btnUnwatched: Button
    private lateinit var btnWatched: Button
    private var token = ""
    private var userId = ""
    private var serverUrl = defaultServer
    private var allItems = listOf<MediaItem>()
    private var filterMode = "ALL"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_main)
            rvMovies = findViewById(R.id.rvMovies); ivBackdrop = findViewById(R.id.ivBackdrop)
            tvHeroTitle = findViewById(R.id.tvHeroTitle); tvHeroMeta = findViewById(R.id.tvHeroMeta)
            tvHeroOverview = findViewById(R.id.tvHeroOverview); etSearch = findViewById(R.id.etSearch)
            btnAll = findViewById(R.id.btnAll); btnUnwatched = findViewById(R.id.btnUnwatched); btnWatched = findViewById(R.id.btnWatched)
            rvMovies.layoutManager = GridLayoutManager(this, if (resources.displayMetrics.widthPixels > resources.displayMetrics.heightPixels) 6 else 3)
            val sp = getSharedPreferences("dune_cfg", Context.MODE_PRIVATE)
            serverUrl = sp.getString("server", defaultServer) ?: defaultServer
            token = sp.getString("token", "") ?: ""; userId = sp.getString("userId", "") ?: ""
            btnAll.setOnClickListener { setFilter("ALL") }; btnUnwatched.setOnClickListener { setFilter("UNWATCHED") }; btnWatched.setOnClickListener { setFilter("WATCHED") }
            findViewById<Button>(R.id.btnSearch).setOnClickListener { applyFilter() }
            findViewById<Button>(R.id.btnConfig).setOnClickListener { showInlineLogin() }
            etSearch.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEARCH) { applyFilter(); true } else false }
            if (token.isEmpty() || userId.isEmpty()) showInlineLogin() else loadMovies()
        } catch (e: Exception) { setContentView(TextView(this).apply { text = "提示: ${e.message}"; textSize = 18f; setPadding(40,40,40,40) }) }
    }

    private fun showInlineLogin() {
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF0B0E14.toInt()); setPadding(60, 60, 60, 60) }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFF161B22.toInt()); setPadding(48, 48, 48, 48) }
        val title = TextView(this).apply { text = "连接群晖 Emby (v2.1)"; textSize = 20f; setTextColor(0xFFFFFFFF.toInt()); setPadding(0,0,0,24) }
        val es = EditText(this).apply { setText(serverUrl); hint = "Emby 地址"; setTextColor(0xFFFFFFFF.toInt()) }
        val eu = EditText(this).apply { hint = "群晖 Emby 用户名"; setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0x88FFFFFF.toInt()) }
        val ep = EditText(this).apply { hint = "密码 (无密码留空)"; setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0x88FFFFFF.toInt()) }
        val status = TextView(this).apply { text = ""; setTextColor(0xFF00E5FF.toInt()); setPadding(0,16,0,16) }
        val btn = Button(this).apply { text = "立即连接"; setBackgroundColor(0xFF00838F.toInt()); setTextColor(0xFFFFFFFF.toInt()) }
        box.addView(title); box.addView(es); box.addView(eu); box.addView(ep); box.addView(status); box.addView(btn)
        root.addView(box); setContentView(root)
        btn.setOnClickListener { serverUrl = es.text.toString().trim().trimEnd('/'); status.text = "正在连接..."; loginEmby(eu.text.toString().trim(), ep.text.toString(), status) }
    }

    private fun loginEmby(u: String, p: String, st: TextView) {
        thread {
            try {
                val c = (URL("$serverUrl/emby/Users/AuthenticateByName").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000; readTimeout = 8000; requestMethod = "POST"; setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("X-Emby-Authorization", "MediaBrowser Client=\"DuneGlassTV\", Device=\"DunePro2\", DeviceId=\"dune001\", Version=\"2.1\""); doOutput = true
                }
                OutputStreamWriter(c.outputStream).use { it.write(JSONObject().put("Username", u).put("Pw", p).toString()) }
                val r = JSONObject(c.inputStream.bufferedReader().readText())
                token = r.getString("AccessToken"); userId = r.getJSONObject("User").getString("Id")
                getSharedPreferences("dune_cfg", Context.MODE_PRIVATE).edit().putString("server", serverUrl).putString("token", token).putString("userId", userId).apply()
                runOnUiThread { recreate() }
            } catch (e: Exception) { runOnUiThread { st.text = "连接失败: ${e.message}" } }
        }
    }

    private fun setFilter(mode: String) {
        filterMode = mode
        btnAll.setBackgroundColor(if (mode == "ALL") 0x8800E5FF.toInt() else 0x33FFFFFF)
        btnUnwatched.setBackgroundColor(if (mode == "UNWATCHED") 0x8800E5FF.toInt() else 0x33FFFFFF)
        btnWatched.setBackgroundColor(if (mode == "WATCHED") 0x8800E5FF.toInt() else 0x33FFFFFF)
        applyFilter()
    }

    private fun applyFilter() {
        val kw = etSearch.text.toString().trim().lowercase()
        val res = allItems.filter { (filterMode == "ALL" || (filterMode == "WATCHED" && it.played) || (filterMode == "UNWATCHED" && !it.played)) && (kw.isEmpty() || it.name.lowercase().contains(kw)) }
        tvHeroOverview.text = "当前筛选：共 ${res.size} 部影片（总片库 ${allItems.size} 部）"
        rvMovies.adapter = MovieAdapter(res)
    }

    private fun loadMovies() {
        thread {
            try {
                val arr = JSONObject(URL("$serverUrl/emby/Users/$userId/Items?IncludeItemTypes=Movie,Series&Recursive=true&Fields=Path,Overview,CommunityRating,ProductionYear,UserData&SortBy=DateCreated,SortName&SortOrder=Descending&Limit=500&api_key=$token").readText()).getJSONArray("Items")
                val list = mutableListOf<MediaItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(MediaItem(o.getString("Id"), o.optString("Name", "未知"), o.optString("ProductionYear", ""), o.optString("CommunityRating", ""), o.optString("Overview", "暂无简介"), o.optString("Path", ""), o.optJSONObject("UserData")?.optBoolean("Played", false) ?: false))
                }
                allItems = list; runOnUiThread { applyFilter() }
            } catch (e: Exception) { runOnUiThread { tvHeroOverview.text = "加载失败: ${e.message}" } }
        }
    }

    private fun playWithDuneNative(item: MediaItem) {
        item.played = true
        thread { try { (URL("$serverUrl/emby/Users/$userId/PlayedItems/${item.id}?api_key=$token").openConnection() as HttpURLConnection).apply { requestMethod = "POST" }.responseCode } catch (_: Exception) {} }
        var smb = item.path
        if (smb.startsWith("/volume1/")) smb = "smb://$nasIp/" + smb.removePrefix("/volume1/")
        else if (smb.startsWith("/volume2/")) smb = "smb://$nasIp/" + smb.removePrefix("/volume2/")
        if (smb.isEmpty()) return
        Toast.makeText(this, "拉起杜恩内核: $smb", Toast.LENGTH_SHORT).show()
        try { startActivity(Intent(Intent.ACTION_VIEW).apply { setDataAndType(Uri.parse(smb), "video/*"); setPackage("com.dunehd.shell"); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) }
        catch (e: Exception) { Toast.makeText(this, "直连路径: $smb (请在杜恩上播放)", Toast.LENGTH_LONG).show() }
    }

    inner class MovieAdapter(private val items: List<MediaItem>) : RecyclerView.Adapter<MovieAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) { val iv: ImageView = v.findViewById(R.id.ivPoster); val tv: TextView = v.findViewById(R.id.tvTitle); val badge: TextView = v.findViewById(R.id.tvWatched) }
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = VH(LayoutInflater.from(p.context).inflate(R.layout.item_movie, p, false))
        override fun getItemCount() = items.size
        override fun onBindViewHolder(h: VH, pos: Int) {
            val m = items[pos]; h.tv.text = m.name; h.badge.visibility = if (m.played) View.VISIBLE else View.GONE
            Glide.with(this@MainActivity).load("$serverUrl/emby/Items/${m.id}/Images/Primary?maxWidth=400&quality=85").into(h.iv)
            h.itemView.setOnFocusChangeListener { v, f ->
                v.animate().scaleX(if (f) 1.07f else 1.0f).scaleY(if (f) 1.07f else 1.0f).setDuration(150).start()
                if (f) { tvHeroTitle.text = m.name; tvHeroMeta.text = "状态: ${if (m.played) "已看" else "未看"} | 年份: ${m.year} | 评分: ${m.rating}"; tvHeroOverview.text = m.overview; Glide.with(this@MainActivity).load("$serverUrl/emby/Items/${m.id}/Images/Backdrop/0?maxWidth=1280&quality=80").into(ivBackdrop) }
            }
            h.itemView.setOnClickListener { playWithDuneNative(m); h.badge.visibility = View.VISIBLE }
        }
    }
}
                }
            }
            for (x in 0 until w) {
                var rSum = 0; var gSum = 0; var bSum = 0; val div = radius * 2 + 1
                for (i in -radius..radius) {
                    val c = tmp[i.coerceIn(0, h - 1) * w + x]
                    rSum += (c shr 16) and 0xff; gSum += (c shr 8) and 0xff; bSum += c and 0xff
                }
                for (y in 0 until h) {
                    pix[y * w + x] = (0xff shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val cOut = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                    val cIn = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                    rSum += ((cIn shr 16) and 0xff) - ((cOut shr 16) and 0xff)
                    gSum += ((cIn shr 8) and 0xff) - ((cOut shr 8) and 0xff)
                    bSum += (cIn and 0xff) - (cOut and 0xff)
                }
            }
        }
        bmp.setPixels(pix, 0, w, 0, 0, w, h)
        return bmp
    }
    private fun loadMovies() {
        thread {
            try {
                val arr = JSONObject(URL("$serverUrl/emby/Users/$userId/Items?IncludeItemTypes=Movie,Series&Recursive=true&Fields=Path,Overview,CommunityRating,ProductionYear,UserData,Genres&SortBy=DateCreated,SortName&SortOrder=Descending&Limit=500&api_key=$token").readText()).getJSONArray("Items")
                val list = mutableListOf<MediaItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val gArr = o.optJSONArray("Genres")
                    val gList = mutableListOf<String>()
                    if (gArr != null) for (j in 0 until gArr.length()) gList.add(gArr.getString(j))
                    list.add(MediaItem(o.getString("Id"), o.optString("Name", "未知"), o.optString("ProductionYear", ""), o.optString("CommunityRating", ""), o.optString("Overview", "暂无简介"), o.optString("Path", ""), o.optJSONObject("UserData")?.optBoolean("Played", false) ?: false, gList))
                }
                allItems = list; runOnUiThread { applyFilter() }
            } catch (e: Exception) { runOnUiThread { tvHeroOverview.text = "加载失败: ${e.message}" } }
        }
    }

    private fun playWithDuneNative(item: MediaItem) {
        item.played = true
        thread { try { (URL("$serverUrl/emby/Users/$userId/PlayedItems/${item.id}?api_key=$token").openConnection() as HttpURLConnection).apply { requestMethod = "POST" }.responseCode } catch (_: Exception) {} }
        var smb = item.path
        if (smb.startsWith("/volume1/")) smb = "smb://$nasIp/" + smb.removePrefix("/volume1/")
        else if (smb.startsWith("/volume2/")) smb = "smb://$nasIp/" + smb.removePrefix("/volume2/")
        if (smb.isEmpty()) return
        Toast.makeText(this, "拉起杜恩内核: $smb", Toast.LENGTH_SHORT).show()
        try { startActivity(Intent(Intent.ACTION_VIEW).apply { setDataAndType(Uri.parse(smb), "video/*"); setPackage("com.dunehd.shell"); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) }
        catch (e: Exception) { Toast.makeText(this, "直连路径: $smb (请在杜恩上播放)", Toast.LENGTH_LONG).show() }
    }

    inner class MovieAdapter(private val items: List<MediaItem>) : RecyclerView.Adapter<MovieAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) { val iv: ImageView = v.findViewById(R.id.ivPoster); val tv: TextView = v.findViewById(R.id.tvTitle); val badge: TextView = v.findViewById(R.id.tvWatched) }
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = VH(LayoutInflater.from(p.context).inflate(R.layout.item_movie, p, false))
        override fun getItemCount() = items.size
        override fun onBindViewHolder(h: VH, pos: Int) {
            val m = items[pos]; h.tv.text = m.name; h.badge.visibility = if (m.played) View.VISIBLE else View.GONE
            Glide.with(this@MainActivity).load("$serverUrl/emby/Items/${m.id}/Images/Primary?maxWidth=400&quality=85").into(h.iv)
            h.itemView.setOnFocusChangeListener { v, f ->
                v.animate().scaleX(if (f) 1.07f else 1.0f).scaleY(if (f) 1.07f else 1.0f).setDuration(150).start()
                if (f) updateHeroAndBlurBackdrop(m)
            }
            h.itemView.setOnClickListener { playWithDuneNative(m); h.badge.visibility = View.VISIBLE }
        }
    }
}

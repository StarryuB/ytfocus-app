package com.ytfocus.app.inject

/** One-tap starter topics. Keywords are ASCII: matching ignores case and Vietnamese accents, so "lap trinh" also catches "lập trình". */
data class Preset(val id: String, val show: Boolean, val keywords: List<String>)

object Presets {
    /** Keywords from the active filter list for the known preset ids, else the built-in ones. */
    val all: List<Preset> get() {
        val fromList = Filters.current.presets.associateBy { it.id }
        return builtin.map { b -> fromList[b.id]?.takeIf { it.keywords.isNotEmpty() } ?: b }
    }

    val builtin = listOf(
        Preset("code", true, listOf("=coding !morse", "=c++", "=c#", "=flutter", "=dart !=board !=boards", "=haskell", "rest api", "compiler", "=vim", "=programmer", "=programmers", "cau truc du lieu", "giai thuat", "programming", "lap trinh", "=code !conduct !dress !promo !discount !coupon !qr !morse !vinci !genetic !dna !=cheat", "websocket", "segfault", "numpy", "kubernetes", "=bash", "sqlite", "node.js", "next.js", "=dev", "kotlin", "python !=monty !=anaconda !=reptile !=rescued !snake care !=morph !=ball",
            "javascript", "typescript", "=java !minecraft !=edition !coffee !=island", "=rust", "golang", "software !=life !vlog", "algorithm !=youtube !=instagram !=tiktok", "algorithms !=youtube !=instagram !=tiktok", "data structures", "thuat toan",
            "leetcode", "=unity !=trailer", "game jam", "=unreal !=trailer !=tournament", "=scripting", "gdscript", "godot", "=vex", "=html", "=css", "game engine", "machine learning", "=langchain", "ai agent", "=api", "=json", "=ctf", "reverse engineering", "=luau", "lua script", "roblox studio", "discord bot", "geometry nodes", "=blueprint", "=blueprints", "unreal engine !trailer", "=arg", "alternate reality game", "android !phone !dien thoai !review !=features !=update", "linux", "=git", "=sql", "=react !cua !=viral !=funny !=reaction !=foreigners !=brits !=indians !=international !=chemistry !=passersby !=challenge", "=reactjs", "docker")),
        Preset("study", true, listOf("=hoc !=vien !=duong !vlog !hai huoc", "bai giang", "lecture", "full course", "crash course", "online course", "khoa hoc", "=math", "toan hoc", "toan lop", "giai toan", "hoc toan", "bai giang toan", "on thi toan", "mon sinh", "de thi", "thi thu", "luyen thi", "on thi", "learn any language", "learn english", "learn math", "=lesson", "=lessons", "tutorial", "teach yourself", "learn spanish", "learn french", "learn japanese", "probability", "memorization", "=course !of course",
            "physics", "vat ly !tri lieu", "tieng anh", "ielts", "=study", "calculus", "=exam",
            "=lop 12", "=lop 11", "=lop 10", "=lop 9", "vat li !tri lieu", "ngu van", "=hoa hoc !=phu", "=sinh hoc", "co so du lieu", "dao ham", "gioi han cua", "cap so cong", "cap so nhan", "luong giac", "hinh hoc", "ham let", "hamlet", "ham-let", "giao duc cong dan", "phan tich bai", "phan tich nhan vat", "phan tich tac pham", "phan tich doan", "tom tat tac pham", "=sgk", "giai bai tap", "=on tap", "=giua ki", "=cuoi ki", "xac suat", "vuong goc", "dong dien khong doi", "quang hop", "dao dong dieu hoa", "khong gian !du lich !=vui", "=toan 10", "=toan 11", "=toan 12", "=li 10", "=li 11", "=li 12", "=ly 10", "=ly 11", "=ly 12", "=hoa 10", "=hoa 11", "=hoa 12", "=sinh 10", "=sinh 11", "=sinh 12", "=van 10", "=van 11", "=van 12", "=su 10", "=su 11", "=su 12", "=dia 10", "=dia 11", "=dia 12", "=tin 10", "=tin 11", "=tin 12", "=cong nghe 10", "=cong nghe 11", "=cong nghe 12", "=gdcd 10", "=gdcd 11", "=gdcd 12")),
        Preset("games", false, listOf("=game !=nba !=nfl !=show !of thrones !=dev !=devlog !=engine !=unity !=unreal !=godot !=code !=coding !=programming !=lam !=jam !=tutorial !=coded !=python !lap trinh", "=games", "gaming", "gameplay !=ability !=programming !=code !=coding !=tutorial", "minecraft", "nintendo", "fortnite", "roblox !=studio !=scripting !=lua", "pubg",
            "lien quan mobile", "lien minh huyen thoai", "^lien quan !=den !=toi", "wild rift", "genshin", "free fire", "valorant", "walkthrough !apartment !house !home !room !tour !hotel !code", "speedrun", "league of legends", "=gta", "counter-strike", "=cs2", "elden ring", "zelda", "=dota", "pokemon", "baldur", "apex legends", "call of duty", "stardew", "overwatch", "hades !mythology", "hollow knight", "dark souls", "silksong", "warzone", "=ea fc", "=fifa !world !cup !wc")),
        Preset("drama", false, listOf("=drama", "=dramas", "kdrama", "scandal", "clickbait", "prank", "=reaction !=time !=honest", "phan ung cua cu dan mang", "phan ung cua dan mang", "dan mang phan ung", "phan ung gay gat", "phan ung cua khan gia", "phan ung cua moi nguoi", "phan ung khi xem", "phan ung cua nguoi xem",
            "boc phot", "gay soc", "=soc !=trang !=cham !=nau !=bay !=nhiet !=nang", "=reacting !=time", "feud", "=exposed !=brick !=wiring"))
    )
}

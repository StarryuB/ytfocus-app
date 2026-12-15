package com.ytfocus.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.Topics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * lane/settings-store-vectors. tests/fixtures/settings-store-vectors.json (tools/gen-settings-store-vectors.py): the 30 toggles with their spec defaults, raw prefs of every type
 * (a wrong type reads as the default, never throws), unknown keys, setToggle/setKeywords, restart (a second store on the same file), old topics JSON, unreadable topics JSON,
 * and the org.json coercion of show/enabled (Android semantics). JS side: tools/settings-store-vectors-test.js. NOT run here (no JVM on the rig).
 */
class SettingsStoreVectorsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val fx = JSONObject(File("../tests/fixtures/settings-store-vectors.json").readText())
    private fun strs(a: JSONArray) = (0 until a.length()).map { a.getString(it) }

    @Test fun theTogglesAndDefaultsAreTheSpec() {
        val t = fx.getJSONObject("toggles")
        assertEquals(t.length(), Config.TOGGLE_FIELDS.size)
        for (k in Config.TOGGLE_FIELDS) assertEquals("default of $k", t.getBoolean(k), Config.valueOf(Config(), k))
        assertEquals(30, Config.TOGGLE_FIELDS.size)
    }

    private fun write(ds: DataStore<Preferences>, p: JSONObject) = runBlocking {
        ds.edit { m ->
            val k = p.getString("key")
            when (p.getString("type")) {
                "bool" -> m[booleanPreferencesKey(k)] = p.getBoolean("value")
                "string" -> m[stringPreferencesKey(k)] = p.getString("value")
                "int" -> m[intPreferencesKey(k)] = p.getInt("value")
                "long" -> m[longPreferencesKey(k)] = p.getLong("value")
                "double" -> m[doublePreferencesKey(k)] = p.getDouble("value")
                "stringset" -> m[stringSetPreferencesKey(k)] = strs(p.getJSONArray("value")).toSet()
            }
        }
    }

    private fun check(name: String, c: Config, s: JSONObject, bad: MutableList<String>, phase: String) {
        val over = s.getJSONObject("toggles"); val dflt = fx.getJSONObject("toggles")
        for (f in Config.TOGGLE_FIELDS) {
            val want = if (over.has(f)) over.getBoolean(f) else dflt.getBoolean(f)
            if (Config.valueOf(c, f) != want) bad.add("[$name/$phase] $f = ${Config.valueOf(c, f)}, want $want")
        }
        for ((k, v) in listOf("keywords" to c.keywords, "hideChannels" to c.hideChannels, "showKeywords" to c.showKeywords, "showChannels" to c.showChannels))
            if (v != strs(s.getJSONArray(k))) bad.add("[$name/$phase] $k = $v, want ${strs(s.getJSONArray(k))}")
    }

    @Test fun storeScenariosMatchTheSpec_andSurviveARestart() {
        val a = fx.getJSONArray("scenarios"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) {
            val s = a.getJSONObject(i); val name = s.getString("name")
            val dir = Files.createTempDirectory("ytf-set").toFile(); val file = File(dir, "p.preferences_pb")
            val s1 = CoroutineScope(SupervisorJob() + Dispatchers.IO); val s2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val ds = SettingsStore.open(file, s1)
                val ps = s.getJSONArray("prefs"); for (j in 0 until ps.length()) write(ds, ps.getJSONObject(j))
                val ws = s.getJSONArray("writes")
                for (j in 0 until ws.length()) { val w = ws.getJSONObject(j); runBlocking { if (w.getString("op") == "toggle") SettingsStore.setToggle(ds, w.getString("field"), w.getBoolean("value")) else SettingsStore.setKeywords(ds, w.getString("text")) } }
                check(name, runBlocking { SettingsStore.configFlow(ds).first() }, s, bad, "same store")
                check(name, runBlocking { SettingsStore.configFlowStrict(ds).first() }, s, bad, "strict")
                releaseStoreScope(s1)
                val again = SettingsStore.open(file, s2)
                check(name, runBlocking { SettingsStore.configFlow(again).first() }, s, bad, "restart")
            } catch (e: Throwable) { bad.add("[$name] threw $e") }
            finally { releaseStoreScope(s1); releaseStoreScope(s2); dir.deleteRecursively() }
        }
        assertTrue("${bad.size} differences:\n" + bad.take(40).joinToString("\n"), bad.isEmpty())
    }

    @Test fun showAndEnabledCoerceLikeAndroidOrgJson() {
        val a = fx.getJSONArray("topicBool"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) {
            val v = a.getJSONObject(i); val raw = v.getJSONObject("topic")
            val got = Topics.parse(JSONArray().put(raw).toString())?.firstOrNull() ?: run { bad.add("#$i unreadable: $raw"); null } ?: continue
            if (!v.isNull("show") && got.show != v.getBoolean("show")) bad.add("#$i show=${raw.opt("show")}: got ${got.show}, want ${v.getBoolean("show")}")
            if (!v.isNull("enabled") && got.enabled != v.getBoolean("enabled")) bad.add("#$i enabled=${raw.opt("enabled")}: got ${got.enabled}, want ${v.getBoolean("enabled")}")
        }
        assertTrue("${bad.size} differences (Android semantics: Boolean or the string true/false in any case, else the default):\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}

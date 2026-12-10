p='app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt'
s=open(p,encoding='utf8').read()
old="""                k in TITLE_KEYS || k in CHANNEL_KEYS -> collectText(r.opt(k), sb)
                k == "overlayMetadata" -> collectText(r.opt(k), sb)
                k == "metadata" -> collectText(r.opt(k), sb)
                k == "accessibility" -> collectText(r.opt(k), sb)"""
new="""                k in TITLE_KEYS || k in CHANNEL_KEYS -> collectText(r.opt(k), sb)
                /* Only the primary text of overlayMetadata is the title; secondaryText is
                   "channel - views - duration" and must not feed keyword matching. */
                k == "overlayMetadata" -> collectText(r.optJSONObject(k)?.opt("primaryText"), sb)
                /* In metadata subtrees (lockupViewModel) collect title/headline text only;
                   view counts and descriptions live in sibling fields. */
                k == "metadata" -> collectTitleFields(r.opt(k), sb)"""
assert old in s, 'textOf block not found'
s=s.replace(old,new)
anchor='    private fun textOf(r: JSONObject): String {'
add='''    /** Collects only title/headline text from a subtree (view counts, descriptions ignored). */
    private fun collectTitleFields(node: Any?, out: StringBuilder, depth: Int = 0) {
        if (depth > 12 || node == null) return
        when (node) {
            is JSONObject -> for (k in node.keys()) {
                val v = node.opt(k)
                if (k in TITLE_KEYS) collectText(v, out)
                else if (v is JSONObject || v is JSONArray) collectTitleFields(v, out, depth + 1)
            }
            is JSONArray -> for (i in 0 until node.length()) collectTitleFields(node.opt(i), out, depth + 1)
        }
    }

    private fun textOf(r: JSONObject): String {'''
assert anchor in s
s=s.replace(anchor,add,1)
open(p,'w',encoding='utf8').write(s)
print('textOf narrowed')

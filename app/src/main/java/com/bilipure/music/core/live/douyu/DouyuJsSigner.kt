package com.bilipure.music.core.live.douyu

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Evaluates Douyu's official `homeH5Enc` JS signing snippet (`ub98484234(rid, did, tt)`)
 * using Android's built-in WebView JavaScript engine (zero extra APK dependencies) with an
 * inline pure-JS MD5 shim (`CryptoJS.MD5`).
 */
class DouyuJsSigner(
    private val appContext: Context,
) {
    private val mutex = Mutex()

    @Volatile
    private var webView: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun evaluateSign(
        jsFuncCode: String,
        roomId: String,
        did: String,
        timestampSec: Long,
    ): String? = mutex.withLock {
        withContext(Dispatchers.Main) {
            val wv = webView ?: WebView(appContext).apply {
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webView = this
            }
            val script = buildString {
                append("(function(){try{")
                append(PURE_JS_MD5_SHIM)
                append('\n')
                append(jsFuncCode)
                append("\nreturn String(ub98484234('")
                append(roomId.replace("'", ""))
                append("','")
                append(did.replace("'", ""))
                append("','")
                append(timestampSec)
                append("'));}catch(e){return 'ERR:'+e;}})();")
            }
            val rawResult = withTimeoutOrNull(4_500L) {
                suspendCancellableCoroutine<String?> { cont ->
                    wv.evaluateJavascript(script) { value ->
                        if (cont.isActive) cont.resume(value)
                    }
                }
            } ?: return@withContext null

            val cleaned = unquoteJsString(rawResult).trim()
            if (cleaned.isBlank() || cleaned == "null" || cleaned.startsWith("ERR:")) null else cleaned
        }
    }

    private fun unquoteJsString(raw: String): String {
        val t = raw.trim()
        if (t.length >= 2 && t.first() == '"' && t.last() == '"') {
            return t.substring(1, t.length - 1)
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
                .replace("\\u0026", "&")
        }
        return t
    }

    companion object {
        // Compact RFC-1321 pure-JS MD5 providing CryptoJS.MD5(s).toString()
        private const val PURE_JS_MD5_SHIM = """
function __md5(str){
  function rl(v,s){return (v<<s)|(v>>>(32-s));}
  function au(x,y){var l=(x&0xFFFF)+(y&0xFFFF);var m=(x>>16)+(y>>16)+(l>>16);return (m<<16)|(l&0xFFFF);}
  function cm(q,a,b,x,s,t){return au(rl(au(au(a,q),au(x,t)),s),b);}
  function ff(a,b,c,d,x,s,t){return cm((b&c)|((~b)&d),a,b,x,s,t);}
  function gg(a,b,c,d,x,s,t){return cm((b&d)|(c&(~d)),a,b,x,s,t);}
  function hh(a,b,c,d,x,s,t){return cm(b^c^d,a,b,x,s,t);}
  function ii(a,b,c,d,x,s,t){return cm(c^(b|(~d)),a,b,x,s,t);}
  var s=unescape(encodeURIComponent(String(str)));
  var n=s.length,x=[];
  for(var i=0;i<n;i++) x[i>>2]|=(s.charCodeAt(i)&0xFF)<<((i%4)*8);
  x[n>>2]|=0x80<<((n%4)*8);
  var l=(((n+8)>>>6)<<4)+14;
  x[l]=n*8;
  var a=1732584193,b=-271733879,c=-1732584194,d=271733878;
  for(var i=0;i<x.length;i+=16){
    var oa=a,ob=b,oc=c,od=d;
    a=ff(a,b,c,d,x[i+0],7,-680876936);d=ff(d,a,b,c,x[i+1],12,-389564586);c=ff(c,d,a,b,x[i+2],17,606105819);b=ff(b,c,d,a,x[i+3],22,-1044525330);
    a=ff(a,b,c,d,x[i+4],7,-176418897);d=ff(d,a,b,c,x[i+5],12,1200080426);c=ff(c,d,a,b,x[i+6],17,-1473231341);b=ff(b,c,d,a,x[i+7],22,-45705983);
    a=ff(a,b,c,d,x[i+8],7,1770035416);d=ff(d,a,b,c,x[i+9],12,-1958414417);c=ff(c,d,a,b,x[i+10],17,-42063);b=ff(b,c,d,a,x[i+11],22,-1990404162);
    a=ff(a,b,c,d,x[i+12],7,1804603682);d=ff(d,a,b,c,x[i+13],12,-40341101);c=ff(c,d,a,b,x[i+14],17,-1502002290);b=ff(b,c,d,a,x[i+15],22,1236535329);
    a=gg(a,b,c,d,x[i+1],5,-165796510);d=gg(d,a,b,c,x[i+6],9,-1069501632);c=gg(c,d,a,b,x[i+11],14,643717713);b=gg(b,c,d,a,x[i+0],20,-373897302);
    a=gg(a,b,c,d,x[i+5],5,-701558691);d=gg(d,a,b,c,x[i+10],9,38016083);c=gg(c,d,a,b,x[i+15],14,-660478335);b=gg(b,c,d,a,x[i+4],20,-405537848);
    a=gg(a,b,c,d,x[i+9],5,568446438);d=gg(d,a,b,c,x[i+14],9,-1019803690);c=gg(c,d,a,b,x[i+3],14,-187363961);b=gg(b,c,d,a,x[i+8],20,1163531501);
    a=gg(a,b,c,d,x[i+13],5,-1444681467);d=gg(d,a,b,c,x[i+2],9,-51403784);c=gg(c,d,a,b,x[i+7],14,1735328473);b=gg(b,c,d,a,x[i+12],20,-1926607734);
    a=hh(a,b,c,d,x[i+5],4,-378558);d=hh(d,a,b,c,x[i+8],11,-2022574463);c=hh(c,d,a,b,x[i+11],16,1839030562);b=hh(b,c,d,a,x[i+14],23,-35309556);
    a=hh(a,b,c,d,x[i+1],4,-1530992060);d=hh(d,a,b,c,x[i+4],11,1272893353);c=hh(c,d,a,b,x[i+7],16,-155497632);b=hh(b,c,d,a,x[i+10],23,-1094730640);
    a=hh(a,b,c,d,x[i+13],4,681279174);d=hh(d,a,b,c,x[i+0],11,-358537222);c=hh(c,d,a,b,x[i+3],16,-722521979);b=hh(b,c,d,a,x[i+6],23,76029189);
    a=hh(a,b,c,d,x[i+9],4,-640364487);d=hh(d,a,b,c,x[i+12],11,-421815835);c=hh(c,d,a,b,x[i+15],16,530742520);b=hh(b,c,d,a,x[i+2],23,-995338651);
    a=ii(a,b,c,d,x[i+0],6,-198630844);d=ii(d,a,b,c,x[i+7],10,1126891415);c=ii(c,d,a,b,x[i+14],15,-1416354905);b=ii(b,c,d,a,x[i+5],21,-57434055);
    a=ii(a,b,c,d,x[i+12],6,1700485571);d=ii(d,a,b,c,x[i+3],10,-1894986606);c=ii(c,d,a,b,x[i+10],15,-1051523);b=ii(b,c,d,a,x[i+1],21,-2054922799);
    a=ii(a,b,c,d,x[i+8],6,1873313359);d=ii(d,a,b,c,x[i+15],10,-30611744);c=ii(c,d,a,b,x[i+6],15,-1560198380);b=ii(b,c,d,a,x[i+13],21,1309151649);
    a=ii(a,b,c,d,x[i+4],6,-145523070);d=ii(d,a,b,c,x[i+11],10,-1120210379);c=ii(c,d,a,b,x[i+2],15,718787259);b=ii(b,c,d,a,x[i+9],21,-343485551);
    a=au(a,oa);b=au(b,ob);c=au(c,oc);d=au(d,od);
  }
  var hex='0123456789abcdef',out='',arr=[a,b,c,d];
  for(var i=0;i<4;i++)for(var j=0;j<4;j++)out+=hex.charAt((arr[i]>>(j*8+4))&15)+hex.charAt((arr[i]>>(j*8))&15);
  return out;
}
var CryptoJS={MD5:function(s){var h=__md5(s);return {toString:function(){return h;}};}};
"""
    }
}

// Applies the stored theme and language before first paint (no light/dark flash, correct RTL).
// Kept as a static file (not inline) so the Content-Security-Policy needs no 'unsafe-inline'.
(function () {
  try {
    var root = document.documentElement;
    var t = localStorage.getItem('dp.theme');
    var dark = t ? t === 'dark' : matchMedia('(prefers-color-scheme: dark)').matches;
    root.dataset.theme = dark ? 'dark' : 'light';
    var meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', dark ? '#070917' : '#f6f7fc');
    var l = localStorage.getItem('dp.locale');
    if (l === 'ar') {
      root.lang = 'ar';
      root.dir = 'rtl';
    } else if (l === 'en') {
      root.lang = 'en';
    }
  } catch (e) {
    /* storage unavailable (private mode): defaults apply */
  }
})();

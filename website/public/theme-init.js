(function () {
  var root = document.documentElement;
  try {
    var saved = window.localStorage.getItem('mikumiku-site-theme');
    var theme = saved === 'dark' || saved === 'light'
      ? saved
      : window.matchMedia('(prefers-color-scheme: dark)').matches
        ? 'dark'
        : 'light';
    root.dataset.theme = theme;
    root.style.colorScheme = theme;
  } catch (e) {
    root.dataset.theme = 'light';
  }
  root.classList.add('js');
})();

// Keeps a page and the frames it makes from writing to the clipboard by themselves. The same script is in BrowserGuard of the app.
(function () {
  var guard = function (w) {
    try {
      if (!w || w.__sumizuriGuard) return;
      Object.defineProperty(w, '__sumizuriGuard', { value: true });
      var refuse = function () { return Promise.reject(new w.DOMException('Blocked', 'NotAllowedError')); };
      var board = w.Clipboard && w.Clipboard.prototype;
      if (board) {
        Object.defineProperty(board, 'writeText', { value: refuse });
        Object.defineProperty(board, 'write', { value: refuse });
      }
      var doc = w.Document.prototype;
      var exec = doc.execCommand;
      Object.defineProperty(doc, 'execCommand', {
        value: function (name) {
          var asked = String(name).toLowerCase();
          if (asked === 'copy' || asked === 'cut') return false;
          return exec.apply(this, arguments);
        },
      });
      var frame = w.HTMLIFrameElement && w.HTMLIFrameElement.prototype;
      ['contentWindow', 'contentDocument'].forEach(function (key) {
        var own = frame && Object.getOwnPropertyDescriptor(frame, key);
        if (!own || !own.get) return;
        Object.defineProperty(frame, key, {
          get: function () {
            var value = own.get.call(this);
            guard(key === 'contentWindow' ? value : value && value.defaultView);
            return value;
          },
        });
      });
    } catch (e) {}
  };
  guard(window);
})();

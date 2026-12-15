(function () {
  if (window.__lehar) return;
  window.__lehar = 1;
  var host = location.hostname;
  function css(text) {
    var s = document.createElement('style');
    s.textContent = text;
    (document.head || document.documentElement).appendChild(s);
  }
  css('ins.adsbygoogle,[id^="google_ads_"],[id^="div-gpt-ad"],iframe[src*="doubleclick.net"]{display:none!important}');

  if (/(^|\.)youtube\.com$/.test(host)) {
    // 1. Remove the ad schedule from player data before the player reads it.
    var keys = ['adPlacements', 'adSlots', 'playerAds', 'adBreakHeartbeatParams'];
    var prune = function (o) {
      if (o && typeof o === 'object') {
        [o, o.playerResponse].forEach(function (t) {
          if (t && typeof t === 'object') keys.forEach(function (k) { if (k in t) delete t[k]; });
        });
      }
      return o;
    };
    var parse = JSON.parse;
    JSON.parse = function () { return prune(parse.apply(this, arguments)); };
    if (window.Response) {
      var json = Response.prototype.json;
      Response.prototype.json = function () { return json.apply(this, arguments).then(prune); };
    }
    prune(window.ytInitialPlayerResponse);
    css('ytm-promoted-sparkles-web-renderer,ytm-companion-ad-renderer,ytm-promoted-video-renderer,'
      + 'ad-slot-renderer,ytm-ad-slot-renderer,ytd-ad-slot-renderer,ytd-banner-promo-renderer,'
      + 'ytm-mealbar-promo-renderer,.ytp-ad-overlay-container{display:none!important}');
    // 2. If an ad still starts, mute it, jump to its end and press Skip.
    var inAd = false, muted = false, rate = 1;
    setInterval(function () {
      var player = document.querySelector('.html5-video-player');
      var v = player && player.querySelector('video');
      if (!v) return;
      if (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')) {
        if (!inAd) { inAd = true; muted = v.muted; rate = v.playbackRate; }
        v.muted = true;
        v.playbackRate = 16;
        if (isFinite(v.duration) && v.duration > 0 && v.currentTime < v.duration - 0.5) v.currentTime = v.duration - 0.1;
        var skip = document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button');
        if (skip) skip.click();
      } else if (inAd) {
        inAd = false;
        v.muted = muted;
        v.playbackRate = rate;
      }
    }, 250);
  }

  if (host === 'open.spotify.com') {
    var media = [];
    var play = HTMLMediaElement.prototype.play;
    HTMLMediaElement.prototype.play = function () {
      if (media.indexOf(this) < 0) media.push(this);
      return play.apply(this, arguments);
    };
    css('[data-testid="ad-slot-container"],[data-testid="hpto-container"]{display:none!important}');
    var on = false, saved = [];
    setInterval(function () {
      var ad = !!document.querySelector('[data-testadtype="ad-type-ad"],[data-testid="context-item-info-ad-subtitle"],'
        + '[data-testid="now-playing-widget"][aria-label*="Advertisement"]');
      var all = media.concat([].slice.call(document.querySelectorAll('audio,video')));
      if (ad) {
        if (!on) { on = true; saved = all.map(function (m) { return [m, m.muted, m.playbackRate]; }); }
        all.forEach(function (m) { m.muted = true; try { m.playbackRate = 16; } catch (e) {} });
      } else if (on) {
        on = false;
        saved.forEach(function (s) { s[0].muted = s[1]; try { s[0].playbackRate = s[2]; } catch (e) {} });
      }
    }, 300);
  }
})();

package id.kakait.musemulti.web

/**
 * Skrip yang disuntikkan ke halaman muse.ai di dalam WebView profil.
 * Ditulis sendiri untuk Kait Muse Multi. Tugasnya:
 * - membaca kuota langganan lewat Server Action halaman itu sendiri,
 *   dengan cadangan membaca teks panel Usage di DOM
 * - mendeteksi nama akun, pesan asisten baru, approval tertunda,
 *   scheduled tasks, dan status sesi
 * - membantu tab Grup mengirim prompt dan membaca balasan terakhir
 */
object PageScripts {

    val observerJs: String = """
    (function() {
      if (window.__kaitInstalled) return;
      if (!location.hostname || location.hostname.indexOf('muse.ai') === -1) return;
      window.__kaitInstalled = true;
      window.__kaitActive = true;

      // WebView latar belakang tetap dianggap terlihat supaya halaman
      // terus menerima pesan baru untuk badge dan notifikasi.
      try {
        Object.defineProperty(document, 'hidden', { configurable: true, get: function() { return false; } });
        Object.defineProperty(document, 'visibilityState', { configurable: true, get: function() { return 'visible'; } });
      } catch (e) {}

      function bridge() { return window.KaitBridge || null; }

      // ---------- status sesi dan VM ----------
      var rawFetch = window.fetch ? window.fetch.bind(window) : null;
      window.__kaitRawFetch = rawFetch;
      if (rawFetch) {
        window.fetch = function() {
          var args = arguments;
          var url = typeof args[0] === 'string' ? args[0] : ((args[0] && args[0].url) || '');
          return rawFetch.apply(window, args).then(function(res) {
            try {
              if (url.indexOf('/api/session') !== -1) {
                res.clone().json().then(function(d) {
                  var b = bridge();
                  if (b && b.onSession) {
                    b.onSession(
                      d && (d.vm_state || d.status) ? String(d.vm_state || d.status) : '',
                      d && d.vm_name ? String(d.vm_name) : '',
                      res.status === 401
                    );
                  }
                }).catch(function() {
                  var b = bridge();
                  if (res.status === 401 && b && b.onSession) b.onSession('', '', true);
                });
              } else if (res.status === 401 && url.indexOf('muse.ai') !== -1) {
                var b2 = bridge();
                if (b2 && b2.onSession) b2.onSession('', '', true);
              }
            } catch (e) {}
            return res;
          });
        };
      }

      // ---------- kuota langganan ----------
      function quotaFromSubscription(sub) {
        if (!sub || typeof sub !== 'object') return null;
        var usage = sub.usage || {};
        var weekly = null;
        if (typeof usage.percentUsed === 'number') weekly = Math.round(usage.percentUsed);
        if (weekly === null && typeof sub.usageRowValueLabel === 'string') {
          var m = sub.usageRowValueLabel.match(/(\d{1,3})\s*%/);
          if (m) weekly = parseInt(m[1], 10);
        }
        var reset = '';
        if (typeof sub.statusSubtitle === 'string' && sub.statusSubtitle.trim()) {
          reset = sub.statusSubtitle
            .replace(/^weekly\s+limit\s+resets?(?:\s+on)?\s+/i, '')
            .replace(/^resets?(?:\s+on)?\s+/i, '').trim();
        } else if (typeof usage.resetsAt === 'number' && usage.resetsAt > 0) {
          reset = new Date(usage.resetsAt * 1000)
            .toLocaleDateString('id-ID', { day: 'numeric', month: 'short', year: 'numeric' });
        }
        var plan = '';
        if (typeof sub.usageRowLabel === 'string') plan = sub.usageRowLabel.trim();
        if (!plan && sub.tier && typeof sub.tier.name === 'string') plan = sub.tier.name.trim();

        var addPct = null, addLeft = '';
        if (typeof sub.topupRowValueLabel === 'string' && sub.topupRowValueLabel.trim()) {
          var am = sub.topupRowValueLabel.match(/(\d{1,3})\s*%\s*used(?:\s*\(([^)]+)\))?/i);
          if (am) { addPct = parseInt(am[1], 10); if (am[2]) addLeft = am[2].trim(); }
          else addLeft = sub.topupRowValueLabel.trim();
        }
        if (addPct === null && typeof sub.topupTotal === 'number' && sub.topupTotal > 0 &&
            typeof sub.topupBalance === 'number') {
          addPct = Math.max(0, Math.min(100,
            Math.round((1 - sub.topupBalance / sub.topupTotal) * 100)));
        }
        var permanent = !!((typeof sub.topupTotal === 'number' && sub.topupTotal > 0) ||
          (typeof sub.topupBalance === 'number' && sub.topupBalance > 0) ||
          (typeof sub.topupRowLabel === 'string' && sub.topupRowLabel.trim()));
        if (weekly === null && addPct === null) return null;
        return {
          planName: plan, weeklyUsedPercent: weekly, weeklyResetText: reset,
          additionalUsedPercent: addPct, additionalLeftText: addLeft,
          additionalPermanent: permanent
        };
      }

      function quotaFromRsc(text) {
        if (!text || text.indexOf('"subscription"') === -1) return null;
        var lines = text.split(/\r?\n/);
        for (var i = 0; i < lines.length; i++) {
          var line = lines[i].trim();
          var colon = line.indexOf(':');
          var json = (colon > 0 && colon <= 4) ? line.slice(colon + 1) : line;
          if (json.charAt(0) !== '{') continue;
          try {
            var parsed = JSON.parse(json);
            if (parsed && parsed.subscription) return quotaFromSubscription(parsed.subscription);
          } catch (e) {}
        }
        return null;
      }

      function quotaFromDom() {
        var text = (document.body && document.body.innerText) || '';
        if (text.indexOf('% used') === -1 && text.indexOf('Weekly limit') === -1) return null;
        var lines = text.split(/\r?\n/).map(function(s) { return s.trim(); }).filter(Boolean);
        var start = 0;
        for (var i = 0; i < lines.length; i++) {
          if (/^usage$/i.test(lines[i])) { start = i + 1; break; }
        }
        var block = lines.slice(start, start + 24);
        var addAt = -1;
        for (var j = 0; j < block.length; j++) {
          if (/additional\s+tokens/i.test(block[j])) { addAt = j; break; }
        }
        var weeklyPart = (addAt >= 0 ? block.slice(0, addAt) : block).join('\n');
        var addPart = (addAt >= 0 ? block.slice(addAt) : []).join('\n');
        var wm = weeklyPart.match(/(\d{1,3})\s*%\s*used/i);
        var rm = weeklyPart.match(/weekly\s+limit\s+resets?(?:\s+on)?\s+([^\n]+)/i);
        var am = addPart.match(/(\d{1,3})\s*%\s*used(?:\s*\(([^)]+)\))?/i);
        var weekly = wm ? parseInt(wm[1], 10) : null;
        var add = am ? parseInt(am[1], 10) : null;
        if (weekly === null && add === null) return null;
        return {
          planName: '', weeklyUsedPercent: weekly,
          weeklyResetText: rm ? rm[1].trim() : '',
          additionalUsedPercent: add,
          additionalLeftText: am && am[2] ? am[2].trim() : '',
          additionalPermanent: /never\s+expires/i.test(addPart)
        };
      }

      function emitQuota(q, manual) {
        if (!q) return false;
        var payload = JSON.stringify(q);
        if (manual || window.__kaitLastQuota !== payload) {
          window.__kaitLastQuota = payload;
          var b = bridge();
          if (b && b.onQuota) b.onQuota(payload, !!manual);
        }
        return true;
      }

      function resolveActionId() {
        if (window.__kaitActionId) return Promise.resolve(window.__kaitActionId);
        var scripts = document.querySelectorAll('script[src*="/_next/static/"]');
        var chain = Promise.resolve(null);
        scripts.forEach(function(s) {
          chain = chain.then(function(found) {
            if (found || !s.src || !window.__kaitRawFetch) return found;
            return window.__kaitRawFetch(s.src, { cache: 'force-cache' })
              .then(function(r) { return r.text(); })
              .then(function(txt) {
                var m = txt.match(/["']([0-9a-f]{40,42})["'][^;\n]{0,160}"fetchSubscriptionAction"/);
                if (m) { window.__kaitActionId = m[1]; return m[1]; }
                return null;
              }).catch(function() { return null; });
          });
        });
        return chain;
      }

      window.__kaitSyncQuota = function(manual) {
        if (window.__kaitQuotaBusy) return Promise.resolve(false);
        window.__kaitQuotaBusy = true;
        return resolveActionId().then(function(actionId) {
          if (!actionId || !window.__kaitRawFetch) return false;
          var paths = [location.pathname || '/', '/'];
          var attempt = function(idx) {
            if (idx >= paths.length) return Promise.resolve(false);
            return window.__kaitRawFetch(paths[idx], {
              method: 'POST', credentials: 'include',
              headers: {
                'Accept': 'text/x-component',
                'Content-Type': 'text/plain;charset=UTF-8',
                'Next-Action': actionId
              },
              body: JSON.stringify([{ includeAgreement: false }])
            }).then(function(res) {
              if (!res || !res.ok) return attempt(idx + 1);
              return res.text().then(function(txt) {
                return emitQuota(quotaFromRsc(txt), manual) || attempt(idx + 1);
              });
            }).catch(function() { return attempt(idx + 1); });
          };
          return attempt(0);
        }).then(function(ok) {
          if (!ok) ok = emitQuota(quotaFromDom(), manual);
          if (!ok && manual) {
            var b = bridge();
            if (b && b.onQuotaFailed) b.onQuotaFailed();
          }
          window.__kaitQuotaBusy = false;
          return ok;
        }).catch(function() {
          window.__kaitQuotaBusy = false;
          return false;
        });
      };

      // ---------- identitas, approval, scheduled tasks ----------
      function scanIdentity() {
        var name = '';
        var el = document.querySelector(
          '[data-testid="hatch-status-panel-sliding-surface"] [data-testid*="identity"], header [data-testid*="user"]');
        if (el && el.textContent) name = el.textContent.trim().split('\n')[0].trim();
        if (!name && document.title) {
          var t = document.title.replace(/\s*[|\-]\s*Muse.*$/i, '').trim();
          if (t && t.toLowerCase() !== 'muse') name = t;
        }
        if (name && name.length <= 60 && name !== window.__kaitIdentity) {
          window.__kaitIdentity = name;
          var b = bridge();
          if (b && b.onIdentity) b.onIdentity(name);
        }
      }

      function scanApprovals() {
        var count = document.querySelectorAll('[data-testid*="approval" i]').length;
        if (count === 0) {
          var buttons = document.querySelectorAll('button');
          var approve = 0;
          buttons.forEach(function(btn) {
            var t = (btn.textContent || '').trim().toLowerCase();
            if (t === 'approve' || t === 'allow' || t === 'setujui' || t === 'izinkan') approve++;
          });
          count = approve;
        }
        if (count !== window.__kaitApprovals) {
          window.__kaitApprovals = count;
          var b = bridge();
          if (b && b.onApprovals) b.onApprovals(count);
        }
      }

      function scanScheduled() {
        var items = [];
        document.querySelectorAll('[data-testid*="scheduled" i]').forEach(function(el) {
          var t = (el.textContent || '').trim().replace(/\s+/g, ' ');
          if (t && t.length <= 120 && items.indexOf(t) === -1) items.push(t);
        });
        var payload = JSON.stringify(items.slice(0, 20));
        if (payload !== window.__kaitScheduled) {
          window.__kaitScheduled = payload;
          var b = bridge();
          if (b && b.onScheduledTasks) b.onScheduledTasks(payload);
        }
      }

      // ---------- pesan asisten baru ----------
      function assistantMessages() {
        return document.querySelectorAll(
          '[data-testid*="assistant-message" i], [data-role="assistant"], [data-message-role="assistant"]');
      }
      window.__kaitMsgCount = assistantMessages().length;
      var observer = new MutationObserver(function() {
        var count = assistantMessages().length;
        if (count > window.__kaitMsgCount) {
          var delta = count - window.__kaitMsgCount;
          window.__kaitMsgCount = count;
          if (!window.__kaitActive) {
            var b = bridge();
            if (b && b.onUnread) b.onUnread(delta);
          }
        } else {
          window.__kaitMsgCount = count;
        }
      });
      if (document.body) observer.observe(document.body, { childList: true, subtree: true });

      setInterval(function() {
        scanIdentity(); scanApprovals(); scanScheduled();
      }, 4000);
      scanIdentity(); scanApprovals(); scanScheduled();

      // ---------- tab Grup ----------
      window.__kaitSendPrompt = function(text) {
        var input = document.querySelector(
          'textarea, [contenteditable="true"][role="textbox"], [contenteditable="true"]');
        if (!input) return 'no-input';
        input.focus();
        if (input.tagName === 'TEXTAREA' || input.tagName === 'INPUT') {
          var setter = Object.getOwnPropertyDescriptor(
            Object.getPrototypeOf(input), 'value');
          if (setter && setter.set) setter.set.call(input, text);
          else input.value = text;
        } else {
          document.execCommand('selectAll', false, null);
          document.execCommand('insertText', false, text);
        }
        input.dispatchEvent(new Event('input', { bubbles: true }));
        input.dispatchEvent(new Event('change', { bubbles: true }));
        setTimeout(function() {
          var send = document.querySelector(
            'button[aria-label*="send" i], button[data-testid*="send" i], button[type="submit"]');
          if (send && !send.disabled) send.click();
          else input.dispatchEvent(new KeyboardEvent('keydown',
            { key: 'Enter', code: 'Enter', bubbles: true }));
        }, 350);
        return 'sent';
      };

      window.__kaitLastReply = function() {
        var msgs = assistantMessages();
        if (!msgs.length) return '';
        var last = msgs[msgs.length - 1];
        return (last.innerText || last.textContent || '').trim().slice(0, 4000);
      };

      window.__kaitClickTestId = function(testId) {
        var el = document.querySelector('[data-testid="' + testId + '"]');
        if (el) { el.click(); return true; }
        return false;
      };
    })();
    """.trimIndent()

    fun setActiveJs(active: Boolean): String =
        "window.__kaitActive = $active; if ($active) { window.__kaitMsgCount = " +
            "document.querySelectorAll('[data-testid*=\"assistant-message\" i]').length; }"

    fun clickTestIdJs(testId: String): String =
        "(function(){ if (window.__kaitClickTestId) return window.__kaitClickTestId('$testId');" +
            " var el=document.querySelector('[data-testid=\"$testId\"]');" +
            " if(el){el.click();return true;} return false; })()"
}

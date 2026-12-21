package id.kakait.musemulti.web

/**
 * Skrip yang disuntikkan ke halaman muse.ai di dalam WebView profil.
 * Ditulis sendiri untuk Kait Muse Multi. Tugasnya:
 * - membaca kuota langganan lewat Server Action halaman itu sendiri,
 *   dengan cadangan membaca teks panel Usage di DOM
 * - mendeteksi nama akun, pesan asisten baru, approval tertunda,
 *   scheduled tasks, dan status sesi
 * - membantu tab Grup mengirim prompt dan membaca balasan terakhir
 *
 * Selector mengikuti struktur DOM Muse saat ini: [role="log"] berisi
 * [data-message-item] dengan data-message-role dan data-message-id.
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
      function visible(el) {
        if (!el) return false;
        var r = el.getBoundingClientRect();
        return r.width > 0 && r.height > 0;
      }
      function loginPane() {
        return Boolean(document.querySelector(
          '[data-testid="native-auth-access-pane"], input[type="password"]'));
      }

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
      function clampPercent(n) {
        if (typeof n !== 'number' || !isFinite(n)) return null;
        return Math.max(0, Math.min(100, Math.round(n)));
      }

      function quotaFromSubscription(sub) {
        if (!sub || typeof sub !== 'object') return null;
        var usage = sub.usage || {};
        var unlimited = usage.state === 'UNLIMITED';
        var status = usage.quotaStatus != null ? usage.quotaStatus : usage.quota_status;
        var weekly = null;
        if (!unlimited) {
          if (status === 'DEPLETED') weekly = 100;
          else weekly = clampPercent(usage.percentUsed != null ? usage.percentUsed : usage.percent_used);
          if (weekly === null && typeof sub.usageRowValueLabel === 'string') {
            var m = sub.usageRowValueLabel.match(/(\d{1,3})\s*%/);
            if (m) weekly = parseInt(m[1], 10);
          }
        }
        var reset = '';
        if (typeof sub.statusSubtitle === 'string' && sub.statusSubtitle.trim()) {
          reset = sub.statusSubtitle
            .replace(/^weekly\s+limit\s+resets?(?:\s+on)?\s+/i, '')
            .replace(/^resets?(?:\s+on)?\s+/i, '').trim();
        } else if (typeof sub.usageRowFooter === 'string' && sub.usageRowFooter.trim()) {
          reset = sub.usageRowFooter.trim();
        } else {
          var resetsAt = usage.resetsAt != null ? usage.resetsAt : usage.resets_at;
          if (typeof resetsAt === 'number' && resetsAt > 0) {
            var ms = resetsAt > 1e11 ? resetsAt : resetsAt * 1000;
            reset = new Date(ms).toLocaleDateString('id-ID', { day: 'numeric', month: 'short', year: 'numeric' });
          }
        }
        var plan = '';
        if (typeof sub.usageRowLabel === 'string') plan = sub.usageRowLabel.trim();
        if (!plan && typeof sub.usage_row_label === 'string') plan = sub.usage_row_label.trim();
        if (!plan && sub.tier && typeof sub.tier.name === 'string') plan = sub.tier.name.trim();

        var addPct = null, addLeft = '';
        var topupLabel = sub.topupRowValueLabel != null ? sub.topupRowValueLabel : sub.topup_row_value_label;
        if (typeof topupLabel === 'string' && topupLabel.trim()) {
          var am = topupLabel.match(/(\d{1,3})\s*%\s*used(?:\s*\(([^)]+)\))?/i);
          if (am) { addPct = parseInt(am[1], 10); if (am[2]) addLeft = am[2].trim(); }
          else addLeft = topupLabel.trim();
        }
        var topupTotal = sub.topupTotal != null ? sub.topupTotal : sub.topup_total;
        var topupBalance = sub.topupBalance != null ? sub.topupBalance : sub.topup_balance;
        if (addPct === null && typeof topupTotal === 'number' && topupTotal > 0 &&
            typeof topupBalance === 'number') {
          addPct = Math.max(0, Math.min(100,
            Math.round((1 - topupBalance / topupTotal) * 100)));
        }
        var permanent = !!((typeof topupTotal === 'number' && topupTotal > 0) ||
          (typeof topupBalance === 'number' && topupBalance > 0) ||
          (typeof sub.topupRowLabel === 'string' && sub.topupRowLabel.trim()) ||
          (typeof sub.topup_row_label === 'string' && sub.topup_row_label.trim()));
        if (!unlimited && weekly === null && addPct === null) return null;
        return {
          planName: plan, weeklyUsedPercent: weekly, weeklyResetText: reset,
          additionalUsedPercent: addPct, additionalLeftText: addLeft,
          additionalPermanent: permanent, unlimited: unlimited
        };
      }

      function findUsage(node, depth) {
        if (!node || typeof node !== 'object' || depth > 10) return null;
        var u = node.usage;
        if (u && typeof u === 'object' &&
            ('state' in u || 'percentUsed' in u || 'percent_used' in u ||
             'quotaStatus' in u || 'quota_status' in u)) return node;
        for (var k in node) {
          if (Object.prototype.hasOwnProperty.call(node, k)) {
            var hit = findUsage(node[k], depth + 1);
            if (hit) return hit;
          }
        }
        return null;
      }

      function quotaFromRsc(text) {
        if (!text) return null;
        var lines = text.split(/\r?\n/);
        for (var i = 0; i < lines.length; i++) {
          var line = lines[i].trim();
          if (line.charAt(0) !== '{' && line.charAt(0) !== '[') continue;
          var colon = line.indexOf(':');
          var json = (colon > 0 && colon <= 4) ? line.slice(colon + 1) : line;
          if (json.charAt(0) !== '{' && json.charAt(0) !== '[') continue;
          try {
            var parsed = JSON.parse(json);
            var node = findUsage(parsed, 0);
            if (node) {
              var q = quotaFromSubscription(node);
              if (q) return q;
            }
          } catch (e) {}
        }
        return null;
      }

      function quotaFromDom() {
        var text = (document.body && document.body.innerText) || '';
        if (text.indexOf('% used') === -1 && text.indexOf('Weekly limit') === -1 &&
            !/unlimited|tanpa batas/i.test(text)) return null;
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
        var unlimited = /unlimited|tanpa batas/i.test(weeklyPart);
        var wm = weeklyPart.match(/(\d{1,3})\s*%\s*used/i);
        var rm = weeklyPart.match(/weekly\s+limit\s+resets?(?:\s+on)?\s+([^\n]+)/i);
        var am = addPart.match(/(\d{1,3})\s*%\s*used(?:\s*\(([^)]+)\))?/i);
        var weekly = wm ? parseInt(wm[1], 10) : null;
        var add = am ? parseInt(am[1], 10) : null;
        if (!unlimited && weekly === null && add === null) return null;
        return {
          planName: '', weeklyUsedPercent: unlimited ? null : weekly,
          weeklyResetText: rm ? rm[1].trim() : '',
          additionalUsedPercent: add,
          additionalLeftText: am && am[2] ? am[2].trim() : '',
          additionalPermanent: /never\s+expires/i.test(addPart),
          unlimited: unlimited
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
                var m = txt.match(/createServerReference\)?\("([0-9a-f]{32,64})"[^)]*"fetchSubscriptionAction"\)/) ||
                  txt.match(/["']([0-9a-f]{40,42})["'][^;\n]{0,160}"fetchSubscriptionAction"/);
                if (m) { window.__kaitActionId = m[1]; return m[1]; }
                return null;
              }).catch(function() { return null; });
          });
        });
        return chain;
      }

      function reportLoginNeeded() {
        var b = bridge();
        if (b && b.onSession) b.onSession('', '', true);
      }

      window.__kaitSyncQuota = function(manual) {
        if (window.__kaitQuotaBusy) return Promise.resolve(false);
        window.__kaitQuotaBusy = true;
        var authCheck = window.__kaitRawFetch
          ? window.__kaitRawFetch('/api/auth/check', {
              method: 'POST', credentials: 'include', cache: 'no-store'
            }).then(function(r) {
              if (r && (r.status === 401 || r.status === 403)) {
                reportLoginNeeded();
                var b = bridge();
                if (b && b.onQuotaFailed) b.onQuotaFailed();
                return { stop: true };
              }
              return { stop: false };
            }).catch(function() { return { stop: false }; })
          : Promise.resolve({ stop: false });
        return authCheck.then(function(auth) {
          if (auth.stop) return false;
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
                body: JSON.stringify([{ includeAgreement: true }])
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
            return ok;
          });
        }).catch(function() {
          return false;
        }).then(function(result) {
          window.__kaitQuotaBusy = false;
          return result;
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
        var count = 0;
        var buttons = document.querySelectorAll('button');
        buttons.forEach(function(btn) {
          if (!visible(btn) || btn.disabled) return;
          var label = ((btn.getAttribute('aria-label') || '') + ' ' + (btn.textContent || '')).trim().toLowerCase();
          if (/^(allow|approve|izinkan|setujui)\b/.test(label)) count++;
        });
        if (count === 0) {
          count = document.querySelectorAll('[data-testid*="approval" i] button').length;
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
      function messageNodes() {
        var log = document.querySelector('[role="log"]');
        if (log) {
          var items = log.querySelectorAll('[data-message-item]');
          if (items.length) return Array.prototype.slice.call(items);
        }
        return Array.prototype.slice.call(document.querySelectorAll(
          '[data-testid*="assistant-message" i], [data-role="assistant"], [data-message-role="assistant"]'));
      }

      function isUserMessage(el) {
        return (el.getAttribute('data-message-role') || '').toLowerCase() === 'user';
      }

      function assistantMessages() {
        return messageNodes().filter(function(el) { return !isUserMessage(el); });
      }

      function textOf(root) {
        var out = '';
        var last = null;
        var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT | NodeFilter.SHOW_ELEMENT);
        for (var n; (n = walker.nextNode());) {
          if (n.nodeType === Node.ELEMENT_NODE) {
            if (n.tagName === 'BR' && out) out += '\n';
            continue;
          }
          var p = n.parentElement;
          if (!p) continue;
          if (!n.nodeValue.trim() || p.closest('button, script, style, svg, [data-copy-exclude], [aria-hidden="true"]')) continue;
          var block = p.closest('pre, p, li, tr, h1, h2, h3, h4, h5, h6, blockquote, div');
          if (last && block !== last) out += '\n';
          out += n.nodeValue;
          last = block;
        }
        return out.trim().replace(/^(assistant|user) message:\s*/i, '');
      }

      window.__kaitMsgCount = assistantMessages().length;
      var scanPending = false;
      var observer = new MutationObserver(function() {
        if (scanPending) return;
        scanPending = true;
        setTimeout(function() {
          scanPending = false;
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
        }, 400);
      });
      if (document.body) observer.observe(document.body, { childList: true, subtree: true });

      var loginReported = false;
      setInterval(function() {
        scanIdentity(); scanApprovals(); scanScheduled();
        if (loginPane()) {
          if (!loginReported) { loginReported = true; reportLoginNeeded(); }
        } else {
          loginReported = false;
        }
      }, 4000);
      scanIdentity(); scanApprovals(); scanScheduled();

      // ---------- tab Grup ----------
      function findEditor() {
        var all = document.querySelectorAll('textarea, [contenteditable="true"], [role="textbox"]');
        var best = null;
        for (var i = 0; i < all.length; i++) {
          var e = all[i];
          if (e.disabled || e.readOnly) continue;
          if (e.closest('[data-testid="hatch-side-chats-panel-content"]')) continue;
          var r = e.getBoundingClientRect();
          if (r.width < 80 || r.height <= 0) continue;
          if (!best || r.bottom > best.getBoundingClientRect().bottom) best = e;
        }
        return best;
      }

      function findSend(editor) {
        var box = editor.parentElement;
        for (var i = 0; box && i < 7; i++, box = box.parentElement) {
          var btn = box.querySelector(
            'button[aria-label*="Send" i], button[aria-label*="Kirim" i], ' +
            'button[data-testid*="send" i], button[type="submit"]');
          if (btn) return btn;
        }
        return null;
      }

      function squash(s) { return (s || '').replace(/\s+/g, ''); }

      window.__kaitSendPrompt = function(text) {
        if (loginPane()) return 'login';
        var input = findEditor();
        if (!input) return 'no-input';
        var old = (input.value != null ? input.value : input.innerText || '').trim();
        if (old && old !== text.trim()) return 'draft';
        input.focus();
        if (input.tagName === 'TEXTAREA' || input.tagName === 'INPUT') {
          var proto = input.tagName === 'TEXTAREA'
            ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
          var setter = Object.getOwnPropertyDescriptor(proto, 'value');
          if (setter && setter.set) setter.set.call(input, text);
          else input.value = text;
        } else {
          getSelection().selectAllChildren(input);
          document.execCommand('insertText', false, text);
        }
        input.dispatchEvent(new Event('input', { bubbles: true }));
        input.dispatchEvent(new Event('change', { bubbles: true }));
        var landed = squash(input.value != null ? input.value : input.innerText);
        if (!landed || landed.indexOf(squash(text)) === -1) return 'rejected';
        setTimeout(function() {
          var send = findSend(input);
          if (send && !send.disabled) {
            send.click();
          } else if (!send) {
            input.dispatchEvent(new KeyboardEvent('keydown',
              { key: 'Enter', code: 'Enter', bubbles: true }));
          }
        }, 350);
        return 'sent';
      };

      window.__kaitLastReply = function() {
        var msgs = assistantMessages();
        if (!msgs.length) return '';
        return textOf(msgs[msgs.length - 1]).slice(0, 4000);
      };

      window.__kaitWorking = function() {
        var stop = document.querySelector('[data-testid="hatch-composer-stop-button"]');
        if (stop && visible(stop)) return true;
        var msgs = messageNodes();
        var last = msgs[msgs.length - 1];
        return Boolean(last && last.querySelector('[aria-busy="true"]'));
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
            "document.querySelectorAll('[role=\"log\"] [data-message-item]:not([data-message-role=\"user\"]), " +
            "[data-testid*=\"assistant-message\" i], [data-role=\"assistant\"], " +
            "[data-message-role=\"assistant\"]').length; }"

    fun clickTestIdJs(testId: String): String =
        "(function(){ if (window.__kaitClickTestId) return window.__kaitClickTestId('$testId');" +
            " var el=document.querySelector('[data-testid=\"$testId\"]');" +
            " if(el){el.click();return true;} return false; })()"
}

package vn.connectopen.doc.data

/**
 * Shared 100% offline CSS & JS bridge injected into HTML-based readers
 * (Word, Email/HTML, EPUB, Structured XML/JSON) for:
 * 1) Real-time TTS Karaoke sentence & word highlighting
 * 2) Caret tap-to-read-from-here coordinate resolution
 * 3) Smooth requestAnimationFrame Auto-Scroll
 * 4) Smart long-press text selection callback (Speak snippet / Share snippet)
 */
object WebEngineBridgeJs {

    const val TTS_AND_POINTER_CSS: String = """
      mark.dc-tts-sent {
        background: rgba(1, 114, 252, 0.14) !important;
        color: inherit !important;
        border-radius: 3px;
        box-decoration-break: clone;
        -webkit-box-decoration-break: clone;
      }
      body.theme-dark mark.dc-tts-sent {
        background: rgba(56, 189, 248, 0.22) !important;
      }
      mark.dc-tts-word {
        background: #0172FC !important;
        color: #FFFFFF !important;
        font-weight: 700 !important;
        border-radius: 4px;
        padding: 0 2px;
        box-shadow: 0 0 0 2px rgba(6, 172, 255, 0.42);
      }
      body.theme-dark mark.dc-tts-word {
        background: #38BDF8 !important;
        color: #0B111E !important;
      }
    """

    fun buildScript(rootSelectorExpr: String): String = """
      (function() {
        if (window.__dcBridgeInstalled) return;
        window.__dcBridgeInstalled = true;

        var ttsState = {
          lastSegIdx: -1,
          lastSearchPos: 0,
          activeSentMarks: [],
          lastScrollAt: 0
        };
        var autoScrollRaf = 0;
        var autoScrollLastTs = 0;
        var autoScrollPxPerSec = 0;
        var autoScrollRemainder = 0;
        var selectionDebounce = 0;

        function getRoot() {
          return $rootSelectorExpr || document.body;
        }

        function unwrapMarks(selector, withinRoot) {
          var scope = withinRoot || document;
          var list = Array.prototype.slice.call(scope.querySelectorAll(selector));
          list.forEach(function(m) {
            var p = m.parentNode;
            if (!p) return;
            while (m.firstChild) p.insertBefore(m.firstChild, m);
            p.removeChild(m);
            p.normalize();
          });
        }

        function clearWordMarks() {
          ttsState.activeSentMarks.forEach(function(m) {
            if (m && m.parentNode) unwrapMarks('mark.dc-tts-word', m);
          });
        }

        window.clearTtsHighlight = function() {
          unwrapMarks('mark.dc-tts-sent, mark.dc-tts-word', document);
          ttsState.lastSegIdx = -1;
          ttsState.lastSearchPos = 0;
          ttsState.activeSentMarks = [];
        };

        function isVisibleNode(node) {
          var el = node.parentElement;
          if (!el) return false;
          var tag = el.tagName;
          if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'NOSCRIPT') return false;
          if (el.closest('.hidden, [hidden]')) return false;
          return true;
        }

        function collectNormalizedTextMap(root) {
          var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null);
          var chars = [];
          var nodeRefs = [];
          var offsetRefs = [];
          var prevWasSpace = true;
          var n;
          while ((n = walker.nextNode())) {
            if (!isVisibleNode(n)) continue;
            var val = n.nodeValue || '';
            for (var i = 0; i < val.length; i++) {
              var ch = val.charAt(i);
              var isWs = /\s/.test(ch);
              if (isWs) {
                if (!prevWasSpace) {
                  chars.push(' ');
                  nodeRefs.push(n);
                  offsetRefs.push(i);
                  prevWasSpace = true;
                }
              } else {
                chars.push(ch);
                nodeRefs.push(n);
                offsetRefs.push(i);
                prevWasSpace = false;
              }
            }
            if (!prevWasSpace) {
              var pEl = n.parentElement;
              var block = pEl && /^(P|DIV|H1|H2|H3|H4|H5|H6|LI|TD|TH|TR|SECTION|ARTICLE)$/i.test(pEl.tagName);
              if (block && n === pEl.lastChild) {
                chars.push(' ');
                nodeRefs.push(n);
                offsetRefs.push(val.length);
                prevWasSpace = true;
              }
            }
          }
          return {
            text: chars.join(''),
            nodes: nodeRefs,
            offsets: offsetRefs
          };
        }

        function wrapRangeInTextNodes(nodes, offsets, normStart, normEnd, className) {
          var slices = [];
          var i = normStart;
          while (i < normEnd && i < nodes.length) {
            var curNode = nodes[i];
            var startOff = offsets[i];
            var endOff = startOff;
            while (i < normEnd && i < nodes.length && nodes[i] === curNode) {
              if (offsets[i] >= endOff) {
                endOff = Math.min((curNode.nodeValue || '').length, offsets[i] + 1);
              }
              i++;
            }
            if (curNode && curNode.parentNode && endOff > startOff) {
              slices.push({ node: curNode, start: startOff, end: endOff });
            }
          }
          var created = [];
          for (var s = slices.length - 1; s >= 0; s--) {
            var sl = slices[s];
            var txt = sl.node.nodeValue || '';
            var before = txt.slice(0, sl.start);
            var mid = txt.slice(sl.start, sl.end);
            var after = txt.slice(sl.end);
            if (!mid) continue;
            var frag = document.createDocumentFragment();
            if (before) frag.appendChild(document.createTextNode(before));
            var mark = document.createElement('mark');
            mark.className = className;
            mark.textContent = mid;
            frag.appendChild(mark);
            if (after) frag.appendChild(document.createTextNode(after));
            sl.node.parentNode.replaceChild(frag, sl.node);
            created.unshift(mark);
          }
          return created;
        }

        function maybeScrollIntoComfortZone(el) {
          if (!el || !el.getBoundingClientRect) return;
          var now = Date.now();
          if (now - ttsState.lastScrollAt < 260) return;
          var r = el.getBoundingClientRect();
          var h = window.innerHeight || 640;
          if (r.top < h * 0.16 || r.bottom > h * 0.80) {
            ttsState.lastScrollAt = now;
            el.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'nearest' });
          }
        }

        function highlightWordInActiveSentence(wordStart, wordEnd) {
          clearWordMarks();
          if (wordEnd <= wordStart || !ttsState.activeSentMarks.length) return;
          var nodes = [];
          var offsets = [];
          ttsState.activeSentMarks.forEach(function(sentMark) {
            if (!sentMark || !sentMark.isConnected) return;
            var w = document.createTreeWalker(sentMark, NodeFilter.SHOW_TEXT, null);
            var tn;
            while ((tn = w.nextNode())) {
              var v = tn.nodeValue || '';
              for (var k = 0; k < v.length; k++) {
                nodes.push(tn);
                offsets.push(k);
              }
            }
          });
          if (!nodes.length) return;
          var s = Math.max(0, Math.min(wordStart, nodes.length - 1));
          var e = Math.max(s + 1, Math.min(wordEnd, nodes.length));
          var wordMarks = wrapRangeInTextNodes(nodes, offsets, s, e, 'dc-tts-word');
          if (wordMarks.length) maybeScrollIntoComfortZone(wordMarks[0]);
        }

        window.highlightTtsPosition = function(segIdx, sentenceText, wordStart, wordEnd) {
          try {
            var q = (sentenceText || '').replace(/\s+/g, ' ').trim();
            if (!q) return;

            if (ttsState.lastSegIdx !== segIdx || !ttsState.activeSentMarks.length) {
              unwrapMarks('mark.dc-tts-sent, mark.dc-tts-word', document);
              ttsState.activeSentMarks = [];
              ttsState.lastSegIdx = segIdx;

              var root = getRoot();
              if (!root) return;
              var map = collectNormalizedTextMap(root);
              var lowerMap = map.text.toLowerCase();
              var lowerQ = q.toLowerCase();

              var searchFrom = Math.max(0, ttsState.lastSearchPos - 16);
              var idx = lowerMap.indexOf(lowerQ, searchFrom);
              var matchLen = lowerQ.length;
              if (idx < 0 && lowerQ.length > 28) {
                var probe = lowerQ.slice(0, 28);
                idx = lowerMap.indexOf(probe, searchFrom);
                if (idx >= 0) matchLen = Math.min(lowerQ.length, map.text.length - idx);
              }
              if (idx < 0) {
                idx = lowerMap.indexOf(lowerQ, 0);
                matchLen = lowerQ.length;
              }
              if (idx >= 0) {
                ttsState.lastSearchPos = idx + matchLen;
                ttsState.activeSentMarks = wrapRangeInTextNodes(
                  map.nodes,
                  map.offsets,
                  idx,
                  idx + matchLen,
                  'dc-tts-sent'
                );
                if (ttsState.activeSentMarks.length) {
                  maybeScrollIntoComfortZone(ttsState.activeSentMarks[0]);
                }
              }
            }

            if (wordEnd > wordStart) {
              highlightWordInActiveSentence(wordStart, wordEnd);
            }
          } catch (e) {}
        };

        window.extractTextFromViewportPoint = function(normX, normY) {
          try {
            var root = getRoot();
            if (!root) return;
            var vx = Math.max(8, Math.min((window.innerWidth || 360) - 8, normX * (window.innerWidth || 360)));
            var vy = Math.max(8, Math.min((window.innerHeight || 640) - 8, normY * (window.innerHeight || 640)));
            var range = null;
            if (document.caretRangeFromPoint) {
              range = document.caretRangeFromPoint(vx, vy);
            } else if (document.caretPositionFromPoint) {
              var pos = document.caretPositionFromPoint(vx, vy);
              if (pos) {
                range = document.createRange();
                range.setStart(pos.offsetNode, pos.offset);
              }
            }

            var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null);
            var n;
            var capturing = false;
            var parts = [];
            var charBudget = 0;

            while ((n = walker.nextNode())) {
              if (!isVisibleNode(n)) continue;
              var val = n.nodeValue || '';
              if (!val.trim()) continue;
              if (!capturing) {
                if (range && n === range.startContainer) {
                  capturing = true;
                  var startOff = Math.max(0, Math.min(range.startOffset || 0, val.length));
                  while (startOff > 0 && !/\s/.test(val.charAt(startOff - 1))) startOff--;
                  var slice = val.slice(startOff).trim();
                  if (slice) { parts.push(slice); charBudget += slice.length; }
                } else {
                  var rectRange = document.createRange();
                  rectRange.selectNodeContents(n);
                  var rects = rectRange.getClientRects();
                  for (var r = 0; r < rects.length; r++) {
                    if (rects[r].bottom >= vy - 8) {
                      capturing = true;
                      parts.push(val.trim());
                      charBudget += val.length;
                      break;
                    }
                  }
                }
              } else {
                parts.push(val.trim());
                charBudget += val.length;
                if (charBudget > 18000) break;
              }
            }

            var out = parts.join(' ').replace(/\s+/g, ' ').trim();
            if (!out) out = (root.innerText || root.textContent || '').trim();
            if (window.DocBridge && window.DocBridge.onCaretSpeakText) {
              window.DocBridge.onCaretSpeakText(out);
            }
          } catch (e) {}
        };

        function stepAutoScroll(ts) {
          if (!autoScrollRaf) return;
          if (!autoScrollLastTs) autoScrollLastTs = ts;
          var dt = Math.min(0.08, Math.max(0, (ts - autoScrollLastTs) / 1000));
          autoScrollLastTs = ts;
          autoScrollRemainder += autoScrollPxPerSec * dt;
          var step = Math.floor(autoScrollRemainder);
          if (step >= 1) {
            autoScrollRemainder -= step;
            var maxY = Math.max(0, (document.documentElement.scrollHeight || document.body.scrollHeight) - (window.innerHeight || 0));
            var curY = window.scrollY || document.documentElement.scrollTop || 0;
            if (curY >= maxY - 2 && maxY > 10) {
              window.setAutoScroll(false, 0);
              if (window.DocBridge && window.DocBridge.onAutoScrollEnded) {
                window.DocBridge.onAutoScrollEnded();
              }
              return;
            }
            window.scrollBy(0, step);
          }
          autoScrollRaf = requestAnimationFrame(stepAutoScroll);
        }

        window.setAutoScroll = function(enabled, pxPerSec) {
          if (autoScrollRaf) {
            cancelAnimationFrame(autoScrollRaf);
            autoScrollRaf = 0;
          }
          autoScrollLastTs = 0;
          autoScrollRemainder = 0;
          if (enabled) {
            autoScrollPxPerSec = Math.max(10, Number(pxPerSec) || 34);
            autoScrollRaf = requestAnimationFrame(stepAutoScroll);
          }
        };

        document.addEventListener('selectionchange', function() {
          if (selectionDebounce) clearTimeout(selectionDebounce);
          selectionDebounce = setTimeout(function() {
            var sel = window.getSelection ? (window.getSelection().toString() || '').trim() : '';
            if (window.DocBridge && window.DocBridge.onTextSelected) {
              window.DocBridge.onTextSelected(sel.length >= 2 ? sel.slice(0, 4000) : '');
            }
          }, 220);
        });
      })();
    """
}

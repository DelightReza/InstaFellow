package com.insta.fellow.unfollow

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Generates small, single-purpose JavaScript DOM probes for Instagram's mobile web UI.
 * All dynamic strings are JSON-encoded to eliminate script injection risk, and scripts
 * return plain string status codes consumed via WebView.evaluateJavascript callbacks.
 */
object InstagramDomScripts {

    private fun jsString(value: String): String = Json.encodeToString(value)

    /**
     * Inspects the current page for action blocks, login walls, unavailable profiles,
     * and whether YOUR OWN Following list / profile is visible.
     */
    fun detectPageStatusJs(ownUsername: String? = null): String {
        val encodedOwn = jsString(ownUsername.orEmpty().lowercase())
        return """
        (function() {
          try {
            var ownUser = $encodedOwn;
            var body = (document.body && document.body.innerText ? document.body.innerText : '').toLowerCase();
            var href = (window.location.href || '').toLowerCase();
            var path = (window.location.pathname || '').toLowerCase();
            var parts = path.split('/').filter(function(p) { return p.length > 0; });
            var reserved = ['explore', 'reels', 'reel', 'direct', 'stories', 'accounts', 'create', 'p', 'tv', 'legal', 'privacy'];
            var pathUser = (parts.length > 0 && reserved.indexOf(parts[0]) === -1) ? parts[0] : '';
            var onOtherUserPath = ownUser.length > 0 && pathUser.length > 0 && pathUser !== ownUser;
            var blockedPhrases = [
              'try again later',
              'we limit how often',
              'action blocked',
              'suspicious activity',
              'confirm it\u2019s you',
              "confirm it's you",
              'help us confirm you own this account',
              'automated behavior',
              'your account has been temporarily locked'
            ];
            var blocked = blockedPhrases.some(function(p) { return body.indexOf(p) !== -1; });
            var loginWall = href.indexOf('/accounts/login') !== -1 ||
              (document.querySelector('input[name="password"]') !== null);
            var unavailable = body.indexOf("sorry, this page isn't available") !== -1 ||
              body.indexOf('sorry, this page isn\u2019t available') !== -1 ||
              body.indexOf('the link you followed may be broken') !== -1 ||
              body.indexOf('page may have been removed') !== -1 ||
              body.indexOf("profile isn't available") !== -1 ||
              body.indexOf('profile isn\u2019t available') !== -1 ||
              body.indexOf('user not found') !== -1 ||
              body.indexOf('page not found') !== -1;
            var dialog = document.querySelector('div[role="dialog"]');
            var followingPath = path.indexOf('/following') !== -1;
            var searchInput = findFollowingSearch();
            var hasEditProfile = document.querySelector('a[href*="/accounts/edit"]') !== null;
            if (!hasEditProfile) {
              var headerBtns = document.querySelectorAll('header a, header button, main a, main button');
              for (var h = 0; h < headerBtns.length; h++) {
                var ht = (headerBtns[h].innerText || '').trim().toLowerCase();
                if (ht === 'edit profile' || ht === 'view archive') {
                  hasEditProfile = true;
                  break;
                }
              }
            }
            var onOwnProfile = !onOtherUserPath &&
              !followingPath &&
              (hasEditProfile || (ownUser.length > 0 && pathUser === ownUser)) &&
              href.indexOf('/explore') === -1 && href.indexOf('/direct') === -1 && href.indexOf('/reels') === -1;
            var ownFollowingOpen = !onOtherUserPath &&
              (dialog !== null || followingPath) &&
              searchInput !== null &&
              (ownUser.length === 0 || pathUser === ownUser);

            function findFollowingSearch() {
              var scope = dialog || document;
              var inputs = scope.querySelectorAll('input[type="text"], input[type="search"], input[aria-label*="Search" i], input[placeholder*="Search" i]');
              for (var i = 0; i < inputs.length; i++) {
                var el = inputs[i];
                var rect = el.getBoundingClientRect();
                if (rect.width > 40 && rect.height > 16) return el;
              }
              return null;
            }

            return JSON.stringify({
              blocked: blocked,
              loginWall: loginWall,
              unavailable: unavailable,
              followingOpen: ownFollowingOpen,
              hasDialog: dialog !== null || followingPath,
              hasSearch: searchInput !== null,
              onProfile: onOwnProfile,
              onOtherUser: onOtherUserPath
            });
          } catch (e) {
            return JSON.stringify({ error: true });
          }
        })();
        """.trimIndent()
    }

    /**
     * Attempts to read the logged-in user's own Instagram handle from the bottom navigation
     * Profile tab or an "Edit profile" page header. Returns lowercase username or "".
     */
    fun detectOwnUsernameJs(): String = """
        (function() {
          try {
            var reserved = ['explore', 'reels', 'reel', 'direct', 'stories', 'accounts', 'create', 'p', 'tv', 'legal', 'privacy', ''];
            function cleanHandle(rawHref) {
              var clean = (rawHref || '').trim().toLowerCase()
                .replace(/^https?:\/\/(www\.)?instagram\.com/, '')
                .replace(/[?#].*$/, '')
                .replace(/^\/|\/$/g, '');
              if (clean && clean.indexOf('/') === -1 && reserved.indexOf(clean) === -1) {
                return clean;
              }
              return '';
            }
            // Prefer the Profile link in navigation bars
            var navLinks = document.querySelectorAll('nav a[href], a[role="link"][href]');
            for (var i = 0; i < navLinks.length; i++) {
              var a = navLinks[i];
              var aria = (a.getAttribute('aria-label') || '').toLowerCase();
              var hasProfileSvg = a.querySelector('svg[aria-label*="Profile" i], img[alt*="profile picture" i]') !== null;
              var hasProfileText = (a.innerText || '').trim().toLowerCase() === 'profile';
              if (aria.indexOf('profile') !== -1 || hasProfileSvg || hasProfileText) {
                var handle = cleanHandle(a.getAttribute('href'));
                if (handle) return handle;
              }
            }
            // Fallback: avatar link in bottom bar
            var bottomLinks = document.querySelectorAll('a[href^="/"]');
            for (var j = bottomLinks.length - 1; j >= 0; j--) {
              var link = bottomLinks[j];
              var r = link.getBoundingClientRect();
              if (r.top > window.innerHeight * 0.78 && r.width > 0 && r.height > 0 && link.querySelector('img')) {
                var h = cleanHandle(link.getAttribute('href'));
                if (h) return h;
              }
            }
            // Fallback: if currently viewing an Edit Profile page, trust URL segment
            if (document.querySelector('a[href*="/accounts/edit"]') !== null) {
              var parts = (window.location.pathname || '').split('/').filter(function(p) { return p.length > 0; });
              if (parts.length === 1 && reserved.indexOf(parts[0].toLowerCase()) === -1) {
                return parts[0].toLowerCase();
              }
            }
            return '';
          } catch (e) {
            return '';
          }
        })();
    """.trimIndent()

    /**
     * Dismisses common Instagram mobile web popups ("Save Info", "Turn on Notifications",
     * "Use the App" banners) if present.
     */
    fun dismissPopupsJs(): String = """
        (function() {
          try {
            var dismissTexts = ['not now', 'cancel', 'continue using web', 'close'];
            var buttons = document.querySelectorAll('button, div[role="button"]');
            for (var i = 0; i < buttons.length; i++) {
              var t = (buttons[i].innerText || '').trim().toLowerCase();
              if (dismissTexts.indexOf(t) !== -1) {
                var rect = buttons[i].getBoundingClientRect();
                if (rect.width > 0 && rect.height > 0) {
                  var parentDialog = buttons[i].closest('div[role="dialog"]');
                  if (parentDialog && t === 'not now') {
                    buttons[i].click();
                    return 'DISMISSED';
                  }
                }
              }
            }
            return 'NONE';
          } catch (e) {
            return 'NONE';
          }
        })();
    """.trimIndent()

    /**
     * Taps the user's own Profile navigation item in Instagram's mobile web bar.
     */
    fun openProfileTabJs(): String = """
        (function() {
          try {
            var reserved = ['explore', 'reels', 'reel', 'direct', 'stories', 'accounts', 'create', 'p', 'tv', ''];
            var navLinks = document.querySelectorAll('nav a[href], a[role="link"][href]');
            for (var i = 0; i < navLinks.length; i++) {
              var a = navLinks[i];
              var aria = (a.getAttribute('aria-label') || '').toLowerCase();
              var hasProfileSvg = a.querySelector('svg[aria-label*="Profile" i], img[alt*="profile picture" i]') !== null;
              var hasProfileText = (a.innerText || '').trim().toLowerCase() === 'profile';
              if (aria.indexOf('profile') !== -1 || hasProfileSvg || hasProfileText) {
                var rect = a.getBoundingClientRect();
                if (rect.width > 0 && rect.height > 0) {
                  a.scrollIntoView({ behavior: 'smooth', block: 'center' });
                  a.dispatchEvent(new MouseEvent('pointerdown', { bubbles: true }));
                  a.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }));
                  a.dispatchEvent(new MouseEvent('pointerup', { bubbles: true }));
                  a.dispatchEvent(new MouseEvent('mouseup', { bubbles: true }));
                  a.click();
                  return 'CLICKED';
                }
              }
            }
            // Fallback: pick profile avatar link near bottom nav with a single path segment
            var bottomLinks = document.querySelectorAll('a[href^="/"]');
            for (var j = bottomLinks.length - 1; j >= 0; j--) {
              var link = bottomLinks[j];
              var r = link.getBoundingClientRect();
              if (r.top > window.innerHeight * 0.78 && r.width > 0 && r.height > 0) {
                var href = (link.getAttribute('href') || '').replace(/^\/|\/$/g, '').toLowerCase();
                if (href && href.indexOf('/') === -1 && reserved.indexOf(href) === -1 && link.querySelector('img')) {
                  link.click();
                  return 'CLICKED';
                }
              }
            }
            return 'NOT_FOUND';
          } catch (e) {
            return 'ERROR';
          }
        })();
    """.trimIndent()

    /**
     * Opens the Following list from the user's own profile page.
     */
    fun openFollowingListJs(): String = """
        (function() {
          try {
            var links = document.querySelectorAll('a[href*="/following"], button, div[role="button"]');
            for (var i = 0; i < links.length; i++) {
              var el = links[i];
              var href = (el.getAttribute('href') || '').toLowerCase();
              var text = (el.innerText || '').trim().toLowerCase();
              var rect = el.getBoundingClientRect();
              if (rect.width <= 0 || rect.height <= 0) continue;
              if (href.indexOf('/following') !== -1 || /\b\d[\d.,km]*\s+following\b/.test(text) || text === 'following') {
                // Skip if this looks like an unfollow button on another person's profile
                if (el.tagName === 'BUTTON' && text === 'following' && href === '') continue;
                el.scrollIntoView({ behavior: 'smooth', block: 'center' });
                el.dispatchEvent(new MouseEvent('pointerdown', { bubbles: true }));
                el.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }));
                el.dispatchEvent(new MouseEvent('pointerup', { bubbles: true }));
                el.dispatchEvent(new MouseEvent('mouseup', { bubbles: true }));
                el.click();
                return 'CLICKED';
              }
            }
            return 'NOT_FOUND';
          } catch (e) {
            return 'ERROR';
          }
        })();
    """.trimIndent()

    /**
     * Sets the Following search input value via React's native value setter so React state updates.
     */
    fun setSearchTextJs(text: String): String {
        val encoded = jsString(text)
        return """
            (function() {
              try {
                var target = $encoded;
                var scope = document.querySelector('div[role="dialog"]') || document;
                var inputs = scope.querySelectorAll('input[type="text"], input[type="search"], input[aria-label*="Search" i], input[placeholder*="Search" i]');
                var input = null;
                for (var i = 0; i < inputs.length; i++) {
                  var r = inputs[i].getBoundingClientRect();
                  if (r.width > 40 && r.height > 16) {
                    input = inputs[i];
                    break;
                  }
                }
                if (!input) return 'NO_INPUT';
                input.focus();
                var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
                setter.call(input, target);
                input.dispatchEvent(new Event('input', { bubbles: true }));
                input.dispatchEvent(new Event('change', { bubbles: true }));
                return 'OK';
              } catch (e) {
                return 'ERROR';
              }
            })();
        """.trimIndent()
    }

    /**
     * Checks the visible Following dialog/list for an exact match to [username].
     * Returns FOUND, NOT_FOUND, LOADING, or NO_LIST.
     */
    fun findSearchMatchJs(username: String): String {
        val encoded = jsString(username.lowercase())
        return """
            (function() {
              try {
                var target = $encoded;
                var scope = document.querySelector('div[role="dialog"]') || document;
                var hasSearch = scope.querySelector('input[type="text"], input[type="search"], input[aria-label*="Search" i], input[placeholder*="Search" i]') !== null;
                if (!hasSearch && window.location.href.toLowerCase().indexOf('/following') === -1) {
                  return 'NO_LIST';
                }
                var bodyText = (scope.innerText || '').toLowerCase();
                var links = scope.querySelectorAll('a[href]');
                for (var i = 0; i < links.length; i++) {
                  var a = links[i];
                  var href = (a.getAttribute('href') || '').trim().toLowerCase();
                  var clean = href.replace(/^https?:\/\/(www\.)?instagram\.com/, '').replace(/[?#].*$/, '').replace(/^\/|\/$/g, '');
                  var label = (a.innerText || '').trim().toLowerCase().replace(/^@/, '');
                  var rect = a.getBoundingClientRect();
                  if (rect.width <= 0 || rect.height <= 0) continue;
                  if (clean === target || label === target) {
                    return 'FOUND';
                  }
                }
                if (bodyText.indexOf('no results found') !== -1 || bodyText.indexOf('no users found') !== -1) {
                  return 'NOT_FOUND';
                }
                var spinner = scope.querySelector('svg[aria-label*="Loading" i], div[role="progressbar"]');
                if (spinner !== null) {
                  return 'LOADING';
                }
                return 'NOT_FOUND';
              } catch (e) {
                return 'ERROR';
              }
            })();
        """.trimIndent()
    }

    /**
     * Clicks the exact matching profile link inside the Following list.
     */
    fun clickSearchMatchJs(username: String): String {
        val encoded = jsString(username.lowercase())
        return """
            (function() {
              try {
                var target = $encoded;
                var scope = document.querySelector('div[role="dialog"]') || document;
                var links = scope.querySelectorAll('a[href]');
                for (var i = 0; i < links.length; i++) {
                  var a = links[i];
                  var href = (a.getAttribute('href') || '').trim().toLowerCase();
                  var clean = href.replace(/^https?:\/\/(www\.)?instagram\.com/, '').replace(/[?#].*$/, '').replace(/^\/|\/$/g, '');
                  var label = (a.innerText || '').trim().toLowerCase().replace(/^@/, '');
                  var rect = a.getBoundingClientRect();
                  if (rect.width <= 0 || rect.height <= 0) continue;
                  if (clean === target || label === target) {
                    a.scrollIntoView({ behavior: 'smooth', block: 'center' });
                    a.dispatchEvent(new MouseEvent('pointerdown', { bubbles: true }));
                    a.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }));
                    a.dispatchEvent(new MouseEvent('pointerup', { bubbles: true }));
                    a.dispatchEvent(new MouseEvent('mouseup', { bubbles: true }));
                    a.click();
                    return 'CLICKED';
                  }
                }
                return 'NOT_FOUND';
              } catch (e) {
                return 'ERROR';
              }
            })();
        """.trimIndent()
    }

    /**
     * Inspects a user profile page to determine the current follow state or errors.
     * Returns BLOCKED, UNAVAILABLE, FOLLOWING, REQUESTED, NOT_FOLLOWING, or LOADING.
     */
    fun inspectProfileActionJs(): String = """
        (function() {
          try {
            var body = (document.body && document.body.innerText ? document.body.innerText : '').toLowerCase();
            if (body.indexOf('try again later') !== -1 || body.indexOf('action blocked') !== -1 || body.indexOf('we limit how often') !== -1) {
              return 'BLOCKED';
            }
            if (body.indexOf("sorry, this page isn't available") !== -1 ||
                body.indexOf('sorry, this page isn\u2019t available') !== -1 ||
                body.indexOf('the link you followed may be broken') !== -1 ||
                body.indexOf('page may have been removed') !== -1 ||
                body.indexOf("profile isn't available") !== -1 ||
                body.indexOf('profile isn\u2019t available') !== -1 ||
                body.indexOf('user not found') !== -1 ||
                body.indexOf('page not found') !== -1) {
              return 'UNAVAILABLE';
            }
            var buttons = document.querySelectorAll('header button, main button, div[role="button"]');
            var sawFollow = false;
            for (var i = 0; i < buttons.length; i++) {
              var b = buttons[i];
              var rect = b.getBoundingClientRect();
              if (rect.width <= 0 || rect.height <= 0) continue;
              var t = (b.innerText || '').trim().toLowerCase();
              if (t === 'following' || t.indexOf('following\n') === 0) return 'FOLLOWING';
              if (t === 'requested') return 'REQUESTED';
              if (t === 'follow' || t === 'follow back') sawFollow = true;
            }
            if (sawFollow) return 'NOT_FOLLOWING';
            return 'LOADING';
          } catch (e) {
            return 'ERROR';
          }
        })();
    """.trimIndent()

    /**
     * Clicks the "Following" or "Requested" button on a user's profile page.
     */
    fun clickFollowingButtonJs(): String = """
        (function() {
          try {
            var buttons = document.querySelectorAll('header button, main button, div[role="button"]');
            for (var i = 0; i < buttons.length; i++) {
              var b = buttons[i];
              var rect = b.getBoundingClientRect();
              if (rect.width <= 0 || rect.height <= 0) continue;
              var t = (b.innerText || '').trim().toLowerCase();
              if (t === 'following' || t.indexOf('following\n') === 0 || t === 'requested') {
                b.scrollIntoView({ behavior: 'smooth', block: 'center' });
                b.dispatchEvent(new MouseEvent('pointerdown', { bubbles: true }));
                b.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }));
                b.dispatchEvent(new MouseEvent('pointerup', { bubbles: true }));
                b.dispatchEvent(new MouseEvent('mouseup', { bubbles: true }));
                b.click();
                return 'CLICKED';
              }
            }
            return 'NOT_FOUND';
          } catch (e) {
            return 'ERROR';
          }
        })();
    """.trimIndent()

    /**
     * Clicks the "Unfollow" (or "Cancel request" for pending private requests) button inside
     * the topmost visible bottom sheet / confirmation dialog.
     * Supports both single-step action sheets and two-step private-profile confirmation popups.
     */
    fun clickConfirmUnfollowJs(): String = """
        (function() {
          try {
            function isVisible(el) {
              if (!el) return false;
              var rect = el.getBoundingClientRect();
              if (rect.width <= 0 || rect.height <= 0) return false;
              var style = window.getComputedStyle ? window.getComputedStyle(el) : null;
              if (style && (style.visibility === 'hidden' || style.display === 'none' || parseFloat(style.opacity || '1') === 0)) {
                return false;
              }
              return true;
            }
            function triggerClick(el) {
              el.scrollIntoView({ behavior: 'smooth', block: 'center' });
              el.dispatchEvent(new MouseEvent('pointerdown', { bubbles: true, cancelable: true }));
              el.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true }));
              el.dispatchEvent(new MouseEvent('pointerup', { bubbles: true, cancelable: true }));
              el.dispatchEvent(new MouseEvent('mouseup', { bubbles: true, cancelable: true }));
              el.click();
            }
            function matchesConfirmText(raw) {
              var t = (raw || '').replace(/\s+/g, ' ').trim().toLowerCase();
              return t === 'unfollow' || t === 'cancel request';
            }
            function findAndClickInScope(scope) {
              var candidates = scope.querySelectorAll('button, div[role="button"], div[role="menuitem"], a[role="button"], a[role="menuitem"]');
              for (var i = candidates.length - 1; i >= 0; i--) {
                var b = candidates[i];
                if (!isVisible(b)) continue;
                var t = (b.innerText || b.textContent || '');
                if (matchesConfirmText(t)) {
                  triggerClick(b);
                  return true;
                }
              }
              // Fallback: clickable row wrapping an inner span/div with exact "Unfollow" text
              var leaves = scope.querySelectorAll('span, div');
              for (var j = leaves.length - 1; j >= 0; j--) {
                var leaf = leaves[j];
                if (leaf.children.length > 0 || !isVisible(leaf)) continue;
                if (matchesConfirmText(leaf.textContent)) {
                  var clickable = leaf.closest('button, div[role="button"], div[role="menuitem"], a') || leaf;
                  if (isVisible(clickable)) {
                    triggerClick(clickable);
                    return true;
                  }
                }
              }
              return false;
            }

            // Inspect dialogs from topmost (last in DOM) to oldest so stacked private-profile popups work
            var dialogs = document.querySelectorAll('div[role="dialog"], div[role="alertdialog"]');
            for (var d = dialogs.length - 1; d >= 0; d--) {
              if (isVisible(dialogs[d]) && findAndClickInScope(dialogs[d])) {
                return 'CLICKED';
              }
            }

            // Fallback when Instagram renders the action sheet outside a role="dialog" portal
            if (findAndClickInScope(document)) {
              return 'CLICKED';
            }

            return 'NOT_FOUND';
          } catch (e) {
            return 'ERROR';
          }
        })();
    """.trimIndent()

    /**
     * Performs a subtle, human-like scroll nudge inside the active dialog or main window.
     */
    fun scrollSlightlyJs(deltaPx: Int): String = """
        (function() {
          try {
            var dialog = document.querySelector('div[role="dialog"]');
            if (dialog) {
              var scrollable = dialog.querySelector('div[style*="overflow"], ul') || dialog;
              scrollable.scrollBy({ top: $deltaPx, behavior: 'smooth' });
            } else {
              window.scrollBy({ top: $deltaPx, behavior: 'smooth' });
            }
            return 'OK';
          } catch (e) {
            return 'ERROR';
          }
        })();
    """.trimIndent()
}

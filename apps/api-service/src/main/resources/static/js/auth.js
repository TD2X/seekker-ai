// The JWT is kept in localStorage. There are NO cookies and NO server session.
const Auth = (function () {
    const KEY = "sekker_token", MAIL = "sekker_email", EXP = "sekker_exp";

    function get(k) { try { return localStorage.getItem(k); } catch (e) { return null; } }
    function set(k, v) { try { localStorage.setItem(k, v); } catch (e) { /* storage not available */ } }
    function del(k) { try { localStorage.removeItem(k); } catch (e) { /* ignore */ } }

    function clear() { del(KEY); del(MAIL); del(EXP); }

    // Returns the token, or null if there is none or it has expired.
    function token() {
        const t = get(KEY);
        const exp = Number(get(EXP) || 0);
        if (!t || (exp && Date.now() > exp)) { clear(); return null; }
        return t;
    }

    // resp = { accessToken, tokenType, expiresIn (seconds) } from POST /auth/login
    function save(resp, email) {
        set(KEY, resp.accessToken);
        set(MAIL, email);
        set(EXP, String(Date.now() + resp.expiresIn * 1000));
    }

    // fetch() that adds the Bearer header. On 401 the user goes back to the login page.
    async function apiFetch(url, options) {
        const opts = Object.assign({}, options);
        opts.headers = Object.assign({}, opts.headers, { Authorization: "Bearer " + token() });
        const res = await fetch(url, opts);
        if (res.status === 401) { clear(); location.href = "/login?expired"; }
        return res;
    }

    return { token, save, clear, apiFetch, email: () => get(MAIL) };
})();

// Runs immediately (the script is in <head>): lets the CSS show the menu only for logged-in users.
if (Auth.token()) document.documentElement.classList.add("authed");
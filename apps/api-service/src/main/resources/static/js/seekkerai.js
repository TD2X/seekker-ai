// ===== Pixel eye logo =====
const EYE = [
    "....XXXXXXX....",
    "..XXXXXXXXXXX..",
    ".XXX.......XXX.",
    "XXX...XXX...XXX",
    "XX...XX.XX...XX",
    "XXX...XXX...XXX",
    ".XXX.......XXX.",
    "..XXXXXXXXXXX..",
    "....XXXXXXX...."
];
function eye(px) {
    let r = "";
    EYE.forEach((row, y) => [...row].forEach((c, x) => {
        if (c === "X") r += `<rect x="${x}" y="${y}" width="1" height="1"/>`;
    }));
    return `<svg viewBox="0 0 15 9" width="${15 * px}" height="${9 * px}" fill="currentColor" shape-rendering="crispEdges">${r}</svg>`;
}
document.querySelectorAll("[data-eye]").forEach(el => {
    el.innerHTML = eye(parseFloat(el.dataset.eye));
    el.style.color = "var(--accent)";
    el.style.display = "block";
});
document.querySelectorAll(".decor").forEach(el => {
    el.dataset.cells.split(" ").forEach(c => {
        const [x, y, a] = c.split(",").map(Number);
        const d = document.createElement("i");
        d.style.left = x * 11 + "px";
        d.style.top = y * 11 + "px";
        d.style.opacity = a;
        el.appendChild(d);
    });
});

// ===== Theme toggle (remembered) =====
(function () {
    const root = document.documentElement;
    try { const s = localStorage.getItem("theme"); if (s) root.dataset.theme = s; } catch (e) { /* ignore */ }
    document.getElementById("theme").addEventListener("click", () => {
        root.dataset.theme = root.dataset.theme === "light" ? "dark" : "light";
        try { localStorage.setItem("theme", root.dataset.theme); } catch (e) { /* ignore */ }
    });
})();

// ===== Helpers =====
const msgBox = document.getElementById("msg");
// text is always written with textContent (never innerHTML), so file names cannot inject HTML.
function showMsg(text, type) {
    if (!msgBox) return;
    msgBox.textContent = text;
    msgBox.className = "alert " + type;
    msgBox.hidden = false;
}
function setBusy(form, busy) {
    form.querySelectorAll("button").forEach(b => { b.disabled = busy; });
}
function formatSize(bytes) {
    return bytes < 1024 * 1024 ? (bytes / 1024).toFixed(0) + " KB" : (bytes / 1024 / 1024).toFixed(1) + " MB";
}
const MAX_BYTES = 25 * 1024 * 1024; // same as spring.servlet.multipart.max-file-size

// ===== Guard: protected pages need a token =====
if (document.querySelector("[data-protected]") && !Auth.token()) {
    location.replace("/login?expired");
}

// ===== Login =====
const loginForm = document.getElementById("loginForm");
if (loginForm) {
    const params = new URLSearchParams(location.search);
    if (params.has("expired")) showMsg("Please log in.", "info");
    if (params.has("registered")) showMsg("Account created. You can log in now.", "success");

    loginForm.addEventListener("submit", async e => {
        e.preventDefault();
        const email = loginForm.elements["email"].value.trim();
        const password = loginForm.elements["password"].value;
        if (!email || !password) { showMsg("Enter email and password.", "error"); return; }
        setBusy(loginForm, true);
        try {
            const res = await fetch("/auth/login", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ email, password })
            });
            if (res.ok) { Auth.save(await res.json(), email); location.href = "/"; return; }
            showMsg(res.status === 401 ? "Invalid email or password." : "Login failed (HTTP " + res.status + ").", "error");
        } catch (err) {
            showMsg("Cannot reach the server.", "error");
        } finally {
            setBusy(loginForm, false);
        }
    });
}

// ===== Register =====
const registerForm = document.getElementById("registerForm");
if (registerForm) {
    registerForm.addEventListener("submit", async e => {
        e.preventDefault();
        const f = registerForm.elements;
        const body = {
            firstName: f["firstName"].value.trim(),
            lastName: f["lastName"].value.trim(),
            email: f["email"].value.trim(),
            password: f["password"].value
        };
        // Same rules as RegisterRequest on the server (the server checks again).
        if (!body.firstName || !body.lastName || !body.email) { showMsg("Fill in all fields.", "error"); return; }
        if (body.password.length < 8 || body.password.length > 72) { showMsg("Password must be 8-72 characters.", "error"); return; }
        setBusy(registerForm, true);
        try {
            const res = await fetch("/auth/register", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(body)
            });
            if (res.status === 201) { location.href = "/login?registered"; return; }
            if (res.status === 409) showMsg("This email is already registered.", "error");
            else if (res.status === 400) showMsg("Invalid data. Check the email and the password length.", "error");
            else showMsg("Registration failed (HTTP " + res.status + ").", "error");
        } catch (err) {
            showMsg("Cannot reach the server.", "error");
        } finally {
            setBusy(registerForm, false);
        }
    });
}

// ===== Logout =====
const logoutBtn = document.getElementById("logoutBtn");
if (logoutBtn) {
    logoutBtn.addEventListener("click", () => { Auth.clear(); location.href = "/login"; });
}

// ===== My PDFs =====
const pdfBody = document.getElementById("pdfBody");
if (pdfBody && Auth.token()) {
    (async () => {
        try {
            const res = await Auth.apiFetch("/documents");
            if (!res.ok) { showMsg("Could not load your PDFs (HTTP " + res.status + ").", "error"); return; }
            const docs = await res.json();
            if (docs.length === 0) { showMsg("You have no PDFs yet. Use Upload PDF.", "info"); return; }
            docs.forEach(d => {
                const tr = document.createElement("tr");
                const name = document.createElement("td"); name.textContent = d.filename;
                const st = document.createElement("td");
                const badge = document.createElement("span");
                badge.className = "badge " + d.status; badge.textContent = d.status; st.appendChild(badge);
                const size = document.createElement("td"); size.textContent = formatSize(d.fileSize);
                const date = document.createElement("td"); date.textContent = new Date(d.createdAt).toLocaleString();
                tr.append(name, st, size, date);
                pdfBody.appendChild(tr);
            });
        } catch (err) {
            showMsg("Cannot reach the server.", "error");
        }
    })();
}

// ===== Upload =====
const uploadForm = document.getElementById("uploadForm");
if (uploadForm) {
    uploadForm.addEventListener("submit", async e => {
        e.preventDefault();
        const file = uploadForm.elements["file"].files[0];
        if (!file) { showMsg("Choose a PDF first.", "error"); return; }
        if (file.size === 0) { showMsg("The file is empty.", "error"); return; }
        if (file.size > MAX_BYTES) { showMsg("The file is too large (max 25 MB).", "error"); return; }
        const fd = new FormData();
        fd.append("file", file);
        setBusy(uploadForm, true);
        try {
            const res = await Auth.apiFetch("/documents/upload", { method: "POST", body: fd });
            if (res.status === 201) showMsg("Uploaded: " + file.name + ". It will be processed soon.", "success");
            else if (res.status === 200) showMsg("You have already uploaded this file. Nothing new was created.", "info");
            else if (res.status === 400) showMsg("Only non-empty PDF files are accepted.", "error");
            else if (res.status === 413) showMsg("The file is too large (max 25 MB).", "error");
            else if (res.status !== 401) showMsg("Upload failed (HTTP " + res.status + "). Try again later.", "error");
        } catch (err) {
            showMsg("Cannot reach the server.", "error");
        } finally {
            setBusy(uploadForm, false);
        }
    });
}

// ===== Homepage: PDF selector + ask form =====
const askForm = document.getElementById("askForm");
if (askForm) {
    const menu = document.getElementById("menu");
    const label = document.getElementById("selLabel");
    const q = document.getElementById("q");

    function boxes() { return [...menu.querySelectorAll("input")]; }
    function updateLabel() {
        const n = boxes().filter(b => b.checked).length;
        label.textContent = n === 0 ? "No PDFs selected" : n === 1 ? "Using 1 selected PDF" : `Using ${n} selected PDFs`;
    }

    if (Auth.token()) {
        (async () => {
            try {
                const res = await Auth.apiFetch("/documents");
                if (!res.ok) { label.textContent = "Could not load PDFs"; return; }
                const docs = await res.json();
                docs.forEach(d => {
                    const l = document.createElement("label");
                    const cb = document.createElement("input");
                    cb.type = "checkbox"; cb.checked = true; cb.value = d.id;
                    cb.addEventListener("change", updateLabel);
                    l.append(cb, " " + d.filename);
                    menu.appendChild(l);
                });
                if (docs.length === 0) label.textContent = "No PDFs yet"; else updateLabel();
            } catch (err) {
                label.textContent = "Server not reachable";
            }
        })();
    }

    document.getElementById("selBtn").addEventListener("click", e => { e.stopPropagation(); menu.classList.toggle("open"); });
    document.addEventListener("click", e => { if (!menu.contains(e.target)) menu.classList.remove("open"); });
    document.getElementById("clearBtn").addEventListener("click", () => {
        boxes().forEach(b => { b.checked = false; });
        q.value = "";
        updateLabel();
    });

    askForm.addEventListener("submit", e => {
        e.preventDefault();
        if (!q.value.trim()) return;
        // The search service is not built yet. We say so honestly instead of showing fake results.
        showMsg("Search is not available yet (planned).", "info");
    });
    q.addEventListener("keydown", e => {
        if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); askForm.requestSubmit(); }
    });
}
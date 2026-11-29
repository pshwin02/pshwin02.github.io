// 농가장터 공통 함수: 홍보 문구 생성, 복사, 토스트
(function () {
  const won = (n) => (Number(n) || 0).toLocaleString("ko-KR") + "원";

  function hashtags(p) {
    const tags = new Set();
    const region = (p.region || "").trim().split(/\s+/);
    region.forEach((r) => r && tags.add(r.replace(/[^\p{L}\p{N}]/gu, "")));
    if (p.category) tags.add(p.category);
    const core = (p.name || "").split(/[\s(]/)[0].replace(/[^\p{L}\p{N}]/gu, "");
    if (core) { tags.add(core); tags.add("산지직송" + core); }
    ["산지직송", "농가직송", "착한농산물", "농부의마음"].forEach((t) => tags.add(t));
    return [...tags].filter(Boolean).slice(0, 10).map((t) => "#" + t).join(" ");
  }

  function productUrl(p) {
    const base = location.origin + location.pathname.replace(/[^/]*$/, "");
    return base + "farm.html#" + encodeURIComponent(p.id || "");
  }

  // 카카오톡/문자 공유용 짧은 글
  function shortPromo(p) {
    const pts = (p.points || []).filter(Boolean).slice(0, 3).map((x) => "✔ " + x).join("\n");
    return [
      `${p.emoji || "🌾"} [${p.region || "산지"}] ${p.name}`,
      `${p.farm || ""}${p.farmer ? " · " + p.farmer : ""}`.trim(),
      "",
      pts,
      "",
      `💰 ${won(p.price)}${p.unit ? " (" + p.unit + ")" : ""}`,
      p.season ? `📅 판매시기: ${p.season}` : "",
      `👉 ${productUrl(p)}`,
    ].filter((l, i, a) => !(l === "" && a[i - 1] === "")).join("\n").replace(/\n{3,}/g, "\n\n").trim();
  }

  // 인스타/블로그용 긴 글
  function longPromo(p) {
    const pts = (p.points || []).filter(Boolean).map((x) => "✅ " + x).join("\n");
    return [
      `${p.emoji || "🌾"} ${p.region || ""} ${p.farm || ""}에서 바로 보내드려요`.replace(/\s+/g, " ").trim(),
      "",
      `“${(p.story || "").trim()}”`,
      p.farmer ? `- ${p.farm} ${p.farmer}` : "",
      "",
      pts,
      "",
      `📦 ${p.name}${p.unit ? " · " + p.unit : ""}`,
      `💰 ${won(p.price)}`,
      p.season ? `📅 ${p.season}` : "",
      "",
      "중간 유통 없이 농부님께 직접 주문하는 상품이에요.",
      "주문·문의는 프로필 링크에서 👆",
      "",
      hashtags(p),
    ].join("\n").replace(/\n{3,}/g, "\n\n").trim();
  }

  async function copyText(text) {
    try {
      await navigator.clipboard.writeText(text);
    } catch (e) {
      const ta = document.createElement("textarea");
      ta.value = text; document.body.appendChild(ta); ta.select();
      try { document.execCommand("copy"); } catch (_) {}
      ta.remove();
    }
    toast("복사했어요! 카톡·인스타에 붙여넣기 하세요");
  }

  let t;
  function toast(msg) {
    let el = document.querySelector(".toast");
    if (!el) { el = document.createElement("div"); el.className = "toast"; document.body.appendChild(el); }
    el.textContent = msg; el.classList.add("show");
    clearTimeout(t); t = setTimeout(() => el.classList.remove("show"), 2200);
  }

  const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

  window.Farm = { won, hashtags, shortPromo, longPromo, productUrl, copyText, toast, esc };
})();

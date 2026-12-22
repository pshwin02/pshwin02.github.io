// 삼랑진장터 공통 함수
(function () {
  const cfg = window.FARM_CONFIG;
  const won = (n) => (Number(n) || 0).toLocaleString("ko-KR") + "원";
  const esc = (s) =>
    String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const digits = (s) => String(s || "").replace(/[^0-9]/g, "");
  const clean = (s) => String(s || "").replace(/[^\p{L}\p{N}]/gu, "");

  // [12,1,2,3] -> "12월~3월", 12개월 전부 -> "연중"
  function seasonText(months) {
    const m = [...new Set((months || []).map(Number).filter((x) => x >= 1 && x <= 12))];
    if (!m.length) return "";
    if (m.length === 12) return "연중";
    const has = (x) => m.includes(x);
    const next = (x) => (x % 12) + 1;
    const prev = (x) => ((x + 10) % 12) + 1;
    const runs = [];
    for (let s = 1; s <= 12; s++) {
      if (has(s) && !has(prev(s))) {
        let e = s;
        while (has(next(e))) e = next(e);
        runs.push(s === e ? `${s}월` : `${s}월~${e}월`);
      }
    }
    return runs.join(", ");
  }

  const siteBase = () => location.origin + location.pathname.replace(/[^/]*$/, "");
  const productUrl = (p) => siteBase() + "index.html#p=" + encodeURIComponent(p.id || "");
  const place = (p) => `삼랑진${p.village ? " " + p.village : ""}`;
  const who = (p) => [p.farm, p.farmer].filter(Boolean).join(" ");

  function hashtags(p) {
    const core = clean((p.name || "").replace(/삼랑진|밀양/g, "").trim().split(/[\s(]/)[0]);
    const tags = ["삼랑진", "밀양", "삼랑진" + (core || "농산물"), core, p.category, "산지직송", "농가직송", "삼랑진장터", "제철농산물", "밀양특산물"];
    return [...new Set(tags.map(clean).filter(Boolean))].map((t) => "#" + t).join(" ");
  }

  const tidy = (lines) => lines.filter((l) => l !== null && l !== undefined).join("\n").replace(/\n{3,}/g, "\n\n").trim();
  const bullets = (p, mark) => (p.points || []).filter(Boolean).map((x) => `${mark} ${x}`).join("\n");

  // 채널별 홍보 글
  const promo = {
    kakao: (p) =>
      tidy([
        `${p.emoji || "🌾"} [${place(p)}] ${p.name}`,
        who(p),
        "",
        bullets(p, "✔"),
        "",
        `💰 ${won(p.price)}${p.unit ? " (" + p.unit + ")" : ""}`,
        seasonText(p.months) ? `📅 ${seasonText(p.months)}` : null,
        p.delivery ? `🚚 ${p.delivery}` : null,
        `👉 주문: ${productUrl(p)}`,
      ]),
    insta: (p) =>
      tidy([
        `${p.emoji || "🌾"} ${place(p)}에서 오늘 보내는 ${p.name}`,
        "",
        `“${(p.story || "").trim()}”`,
        `— ${who(p)}`,
        "",
        bullets(p, "✅"),
        "",
        `📦 ${p.unit || p.name}`,
        `💰 ${won(p.price)}`,
        seasonText(p.months) ? `📅 ${seasonText(p.months)}` : null,
        "",
        "중간 유통 없이 농부님 밭에서 바로 갑니다.",
        "주문은 프로필 링크 '삼랑진장터'에서 👆",
        "",
        hashtags(p),
      ]),
    blog: (p) =>
      tidy([
        `[삼랑진장터] ${place(p)} ${p.farm}의 ${p.name} — 산지에서 바로 보내드립니다`,
        "",
        `안녕하세요, 삼랑진 농가의 상품을 대신 소개해드리는 삼랑진장터입니다.`,
        `오늘 소개할 상품은 ${place(p)} ${who(p)}님이 직접 기른 「${p.name}」입니다.`,
        "",
        "■ 농부님 이야기",
        (p.story || "").trim(),
        "",
        "■ 이런 점이 좋아요",
        bullets(p, "-"),
        "",
        "■ 상품 정보",
        `- 구성: ${p.unit || "-"}`,
        `- 가격: ${won(p.price)}`,
        seasonText(p.months) ? `- 판매 시기: ${seasonText(p.months)}` : null,
        p.delivery ? `- 받는 방법: ${p.delivery}` : null,
        "",
        "■ 주문 방법",
        `아래 링크에서 수량과 주소를 적어 보내주시면 농부님께 바로 전달해 드립니다.`,
        productUrl(p),
        "",
        hashtags(p),
      ]),
    danggeun: (p) =>
      tidy([
        `${p.emoji || "🌾"} ${p.name} 농가 직판 (${place(p)})`,
        "",
        `${who(p)}님이 직접 키운 ${p.category || "농산물"}입니다.`,
        (p.story || "").trim(),
        "",
        bullets(p, "•"),
        "",
        `가격: ${won(p.price)}${p.unit ? " / " + p.unit : ""}`,
        p.delivery ? `받는 방법: ${p.delivery}` : null,
        "",
        `주문·문의: ${productUrl(p)}`,
      ]),
  };

  function smsHref(body, to) {
    return `sms:${digits(to || cfg.phone)}?&body=${encodeURIComponent(body)}`;
  }

  async function copyText(text, msg) {
    try {
      await navigator.clipboard.writeText(text);
    } catch (e) {
      const ta = document.createElement("textarea");
      ta.value = text;
      document.body.appendChild(ta);
      ta.select();
      try { document.execCommand("copy"); } catch (_) {}
      ta.remove();
    }
    toast(msg || "복사했어요. 붙여넣기 하세요.");
  }

  let timer;
  function toast(msg) {
    let el = document.querySelector(".toast");
    if (!el) {
      el = document.createElement("div");
      el.className = "toast";
      el.setAttribute("role", "status");
      document.body.appendChild(el);
    }
    el.textContent = msg;
    el.classList.add("show");
    clearTimeout(timer);
    timer = setTimeout(() => el.classList.remove("show"), 2400);
  }

  // 상품 카드 (장터·미리보기 공용)
  function cardHTML(p, opts = {}) {
    const thumb = p.image
      ? `<img src="${esc(p.image)}" alt="${esc(p.name)}" loading="lazy">`
      : `<span aria-hidden="true">${esc(p.emoji || "🌾")}</span>`;
    const st = p.status && p.status !== "판매중" ? `<span class="tag tag-${p.status === "품절" ? "off" : "pre"}">${esc(p.status)}</span>` : "";
    const tagName = opts.static ? "div" : "button";
    return `
    <${tagName} class="p-card${p.status === "품절" ? " is-off" : ""}" ${opts.static ? "" : `type="button" data-open="${esc(p.id)}"`}>
      <div class="p-thumb">${thumb}${p.sample ? '<span class="tag tag-sample">예시</span>' : ""}${st}</div>
      <div class="p-body">
        <div class="p-where">${esc(place(p))} · ${esc(p.farm || "")}</div>
        <div class="p-name">${esc(p.name)}</div>
        <div class="p-story">${esc(p.story || "")}</div>
        <div class="p-foot">
          <span class="p-price">${won(p.price)}</span>
          <span class="p-unit">${esc(p.unit || "")}</span>
        </div>
      </div>
    </${tagName}>`;
  }

  // 사업자 정보·고지 (푸터)
  function footerHTML() {
    const b = cfg.biz || {};
    const rows = [
      b.name && `상호 ${esc(b.name)}`,
      b.owner && `대표 ${esc(b.owner)}`,
      b.regNo && `사업자등록번호 ${esc(b.regNo)}`,
      b.salesNo && `통신판매업 신고 ${esc(b.salesNo)}`,
      b.address && esc(b.address),
    ].filter(Boolean);
    return `
      <div class="wrap foot-grid">
        <div>
          <div class="foot-brand">🍓 ${esc(cfg.brand)}</div>
          <p>${esc(cfg.area)} 농가의 상품을 대신 소개하고 주문을 연결합니다.</p>
          <p class="foot-biz">${rows.join(" · ")}</p>
        </div>
        <div class="foot-links">
          <a href="index.html">장터</a>
          <a href="register.html">농가 입점 신청</a>
          <a href="admin.html">운영자 도구</a>
          <a href="../index.html">공돌이의 경제이야기</a>
        </div>
      </div>
      <div class="wrap foot-note">
        ${esc(cfg.brand)}는 통신판매중개자로서 거래 당사자가 아니며, 상품의 품질·배송·환불 책임은 각 판매 농가에 있습니다.
        주문서에 적으신 개인정보는 이 사이트에 저장되지 않고, 주문 전달 목적으로만 운영자와 해당 농가에 전달됩니다.
      </div>`;
  }

  window.Farm = { cfg, won, esc, digits, seasonText, productUrl, place, who, hashtags, promo, smsHref, copyText, toast, cardHTML, footerHTML };

  document.addEventListener("DOMContentLoaded", () => {
    const f = document.querySelector("footer.site-foot");
    if (f) f.innerHTML = footerHTML();
    document.querySelectorAll("[data-brand]").forEach((el) => (el.textContent = cfg.brand));
    document.querySelectorAll("[data-rate]").forEach((el) => (el.textContent = cfg.commissionRate + "%"));
    document.querySelectorAll("[data-tel]").forEach((el) => (el.href = "tel:" + digits(cfg.phone)));
    document.querySelectorAll("[data-tel-text]").forEach((el) => (el.textContent = cfg.phone));
  });
})();

import io
rules=open('/tmp/claude-0/s/233740366239/scratchpad/rules.json',encoding='utf-8').read()
html = r'''<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>건강 영상실</title>
<meta name="claude:search" content="건강 쇼츠를 올리기 전에 영상과 대본을 보고 금지 표현을 자동으로 검사한 뒤 승인하거나 비승인하는 검수 방. 광고 심의 점검, 영상 승인 대기함과 비슷해요.">
<style>
:root{color-scheme:only light!important;--bg:#f6faf7;--card:#fff;--fg:#1f2a24;--sub:#66756c;--line:#dbe6de;--sunk:#edf4ef;--main:#2f7a4f;--hot:#c9341b;--warn:#b7791f;
 --ui:"Noto Sans KR","Apple SD Gothic Neo","Malgun Gothic",sans-serif;--px:max(clamp(16px,3.2vw,48px),env(safe-area-inset-left,0px))}
*{box-sizing:border-box;min-width:0}
body{margin:0;background:var(--bg);color:var(--fg);font:400 16px/1.55 var(--ui);word-break:keep-all;overflow-wrap:anywhere}
button,input,select,textarea{font:inherit;color:inherit}button{cursor:pointer}
:focus-visible{outline:2px solid var(--main);outline-offset:3px}
h1,h2,p,ul{margin:0;padding:0}ul{list-style:none}
small,.meta{color:var(--sub);font-size:14px}
header{padding:28px var(--px) 8px;max-width:1320px;margin:auto}
header h1{font-size:clamp(28px,4vw,44px);letter-spacing:-.03em}
header p{color:var(--sub);max-width:60ch;margin-top:6px}
main{padding:12px var(--px) 96px;max-width:1320px;margin:auto}
.figs{display:flex;gap:28px;margin:16px 0}.figs b{display:block;font-size:26px}.figs .hot b{color:var(--hot)}
.chips{display:flex;flex-wrap:wrap;gap:8px;margin:8px 0 16px}
.chips button{border:1px solid var(--line);background:var(--card);border-radius:99px;padding:8px 16px}
.chips button[aria-pressed=true]{background:var(--fg);color:#fff;border-color:var(--fg)}
.rvs{display:grid;grid-template-columns:repeat(auto-fill,minmax(min(100%,360px),1fr));gap:20px;align-items:start}
.rv{background:var(--card);border:1px solid var(--line);border-radius:10px;overflow:hidden}.rv.hot{border-color:var(--main)}
.rv video{display:block;width:100%;aspect-ratio:9/16;max-height:min(56vh,520px);background:#000;object-fit:contain}
.bd{padding:14px 16px 16px;display:grid;gap:10px}
.tt{font-weight:700;font-size:17px}
.mt{display:flex;flex-wrap:wrap;gap:6px;align-items:center;color:var(--sub);font-size:14px}
.pill{border:1px solid var(--line);border-radius:99px;padding:1px 10px;font-size:13px;font-weight:600}
.pill.warn{color:var(--hot);border-color:var(--hot)}.pill.good{color:var(--main);border-color:var(--main)}.pill.mid{color:var(--warn);border-color:var(--warn)}
textarea,input[type=text],select{width:100%;border:1px solid var(--line);border-radius:8px;padding:10px 12px;background:#fff}
textarea{min-height:84px;resize:vertical}
.btn{border:1px solid var(--line);background:var(--card);border-radius:8px;padding:10px 16px;font-weight:600}
.btn.main{background:var(--main);border-color:var(--main);color:#fff}.btn.bad{color:var(--hot);border-color:var(--hot)}
.btn:disabled{opacity:.45;cursor:not-allowed}
.acts{display:flex;flex-wrap:wrap;gap:8px}
.chk{border-radius:8px;padding:10px 12px;font-size:14px;display:grid;gap:8px}
.chk.block{background:#fdecea;border:1px solid #f1b5ac}.chk.review{background:#fff6e0;border:1px solid #ecd28f}.chk.ok{background:var(--sunk);border:1px solid var(--line)}
.chk b{font-size:15px}.chk li{padding:6px 0;border-top:1px dashed rgba(0,0,0,.12)}.chk li:first-child{border-top:0}
.chk mark{background:#ffd9d2;padding:0 3px;border-radius:3px}.chk.review mark{background:#ffe9a8}
.chk em{font-style:normal;color:var(--sub);display:block}
.req li{background:var(--sunk);padding:8px 10px;border-radius:6px;margin-top:4px}
details summary{cursor:pointer;color:var(--sub);font-size:14px}
.up{margin-top:28px;border-top:1px solid var(--line);padding-top:16px;display:grid;gap:10px}
.row{display:grid;gap:8px;grid-template-columns:repeat(auto-fit,minmax(200px,1fr))}
.empty{color:var(--sub);padding:28px 0}
.note{color:var(--sub);font-size:14px;margin-top:24px;max-width:70ch}
#toast{position:fixed;left:50%;bottom:24px;transform:translateX(-50%);background:var(--fg);color:#fff;padding:10px 18px;border-radius:99px;opacity:0;transition:opacity .2s;pointer-events:none;z-index:20;max-width:90vw}
#toast.on{opacity:1}
.ck{display:grid;gap:4px;font-size:14px}.ck label{display:flex;gap:8px;align-items:flex-start}
</style></head><body>
<header><h1>건강 영상실</h1><p>건강 쇼츠를 올리기 전에 영상과 대본을 봐요. 대본에 금지 표현이 있으면 승인 단추가 눌리지 않아요. 검사기는 글자만 보니까 화면·썸네일·AI 인물은 직접 확인해 주세요.</p></header>
<main id="app"></main><div id="toast" role="status"></div>
<script type="application/json" id="rules">__RULES__</script>
<script>
function h(tag,attrs,...kids){const e=document.createElement(tag);for(const k in attrs||{}){const v=attrs[k];if(v==null||v===false)continue;
  if(k==="on")for(const n in v)e.addEventListener(n,v[n]);else if(k==="css")for(const n in v)e.style.setProperty(n,v[n]);else e.setAttribute(k,v===true?"":v)}
  e.append(...kids.flat(9).filter(x=>x!=null&&x!==false).map(x=>x instanceof Node?x:document.createTextNode(String(x))));return e}
const p2=n=>String(n).padStart(2,"0"),when=t=>{const d=new Date(t);return (d.getMonth()+1)+"/"+d.getDate()+" "+p2(d.getHours())+":"+p2(d.getMinutes())};
const mmss=s=>Math.floor(s/60)+":"+p2(Math.floor(s%60));
function toast(m){const t=document.getElementById("toast");t.textContent=m;t.classList.add("on");clearTimeout(toast.t);toast.t=setTimeout(()=>t.classList.remove("on"),3200)}
/* ── 금지 표현 검사 (research/health/banned_phrases.json 과 같은 규칙) ── */
const RULES=JSON.parse(document.getElementById("rules").textContent).map(r=>{try{return{...r,re:new RegExp(r.p,"g")}}catch{return null}}).filter(Boolean);
const LABEL="[라벨인용]";
const NEED=[["수수료 고지",/쿠팡\s*파트너스\s*활동의\s*일환으로[^.\n]{0,30}수수료를\s*제공받/],["의학적 조언 아님",/의학적\s*(?:조언|진단|치료)[^.\n]{0,20}(?:아닙니다|아님|대신하지)/],["AI 제작 표시",/(?:AI|인공지능)[^.\n]{0,20}(?:제작|생성|활용|사용|가상\s*인물)/],["전문가 상담 안내",/(?:의사|약사|의료기관|전문가)[^.\n]{0,15}(?:상의|상담)/]];
function scan(text){const hits=[];String(text||"").split(/\r?\n/).forEach((raw,i)=>{const line=raw.normalize("NFKC").replace(/[​‌‍⁠﻿]/g,"");if(!line.trim())return;const q=line.includes(LABEL);
  for(const r of RULES){r.re.lastIndex=0;let m;while((m=r.re.exec(line))){if(!m[0]){r.re.lastIndex++;continue}hits.push({line:i+1,match:m[0],sev:(q&&r.v==="block")?"review":r.v,why:r.w,sug:r.s,cat:r.c,quoted:q&&r.v==="block"})}}});return hits}
function check(r){const hits=[...scan(r.script).map(x=>({...x,where:"대본"})),...scan(r.title).map(x=>({...x,where:"제목"})),...scan(r.desc).map(x=>({...x,where:"설명란"}))];
  const miss=r.product?NEED.filter(([n,re])=>!re.test(((r.desc||"")+"\n"+(r.script||"")).normalize("NFKC"))).map(x=>x[0]):[];
  return{blocks:hits.filter(x=>x.sev==="block"),reviews:hits.filter(x=>x.sev!=="block"),miss,none:!String(r.script||"").trim()}}
/* ── 상태 ── */
let db=null,assets=null,RV=null,err="",F="볼 것",upBusy=false;const txt={},memo={},seen={};
const RS={"검토 대기":"warn","수정 요청":"mid","수정 중":"mid","최종 확인":"warn","승인":"good","비승인":""};
const blob=id=>/^[\w-]{6,}$/.test(id||"")?"/_blob/"+id:"";
const last=r=>(r.videos||[]).slice(-1)[0]||{};
const RQ=["효능처럼 들리는 말 빼기","자막 더 크게","목소리 천천히","수수료 문구 넣기","출처 화면에 넣기","제품은 사실 정보만"];
function soft(){const a=document.activeElement;if(a&&/INPUT|TEXTAREA|SELECT|VIDEO/.test(a.tagName))return;if([...document.querySelectorAll("video")].some(v=>!v.paused))return;render()}
async function set(e,r,patch,msg){const b=e&&e.currentTarget;if(b)b.disabled=true;try{await db.doc("reviews/"+r.id).update({...patch,updatedAt:Date.now()});toast(msg);return true}catch{if(b)b.disabled=false;toast("저장하지 못했어요. 잠시 뒤 다시 눌러 주세요.");return false}}
async function ask(e,r){const t=(txt[r.id]||"").trim();if(t.length<2){toast("고칠 점을 적어 주세요");return}
  if(await set(e,r,{status:"수정 요청",requests:[...(r.requests||[]),{round:last(r).round||1,at:Date.now(),text:t}]},"고칠 점을 보냈어요."))txt[r.id]=""}
function decide(e,r,v){const c=check(r);if(v==="승인"&&(c.blocks.length||c.miss.length||c.none)){toast("차단 표현이나 빠진 고지가 있어 승인할 수 없어요");return}
  set(e,r,{status:v,decidedAt:Date.now(),memo:(memo[r.id]||"").trim(),checked:{blocks:c.blocks.length,reviews:c.reviews.length,at:Date.now()}},v==="승인"?"승인했어요.":"비승인했어요. 이 영상은 올리지 않아요.")}
async function upload(file,meta,r){if(!assets||!db){toast("claude.ai에서 로그인해서 열어 주세요");return}
  if(!/^video\//.test(file.type)){toast("영상 파일을 골라 주세요");return}if(file.size>32*1024*1024){toast("32MB보다 큰 영상은 올릴 수 없어요");return}
  upBusy=true;render();
  try{const a=await assets.upload(file),now=Date.now();
    if(r){await db.doc("reviews/"+r.id).update({videos:[...(r.videos||[]),{round:(last(r).round||1)+1,asset:a.id,at:now,note:"직접 올림"}],script:meta.script??r.script,status:"최종 확인",updatedAt:now});toast("수정본을 올렸어요")}
    else{await db.collection("reviews").add({title:meta.title||file.name.replace(/\.[^.]+$/,""),kind:meta.kind,product:meta.kind==="상품 영상",script:meta.script||"",desc:meta.desc||"",file:file.name,made:now,videos:[{round:1,asset:a.id,at:now,note:"직접 올림"}],status:"검토 대기",requests:[],updatedAt:now});toast("검수할 영상을 올렸어요")}}
  catch{toast("영상을 올리지 못했어요")}finally{upBusy=false;render()}}
function hitList(L){return h("ul",{},L.slice(0,12).map(x=>h("li",{},x.where+" "+x.line+"행 ",h("mark",{},x.match),h("em",{},x.why),h("em",{},"고치기: "+x.sug),x.quoted?h("em",{},"라벨 인용 표시됨: 라벨 원문과 토씨까지 대조하세요"):null)),L.length>12?h("li",{},"…외 "+(L.length-12)+"건"):null)}
function checkBox(r,c){
  if(c.none)return h("div",{class:"chk block"},h("b",{},"대본이 없어요"),"대본이 있어야 검사하고 승인할 수 있어요. 아래에서 대본을 넣어 주세요.");
  const out=[];
  if(c.blocks.length)out.push(h("div",{class:"chk block"},h("b",{},"차단 표현 "+c.blocks.length+"건 — 승인할 수 없어요"),hitList(c.blocks)));
  if(c.miss.length)out.push(h("div",{class:"chk block"},h("b",{},"빠진 필수 고지 "+c.miss.length+"건"),c.miss.join(", ")+" (상품 영상은 설명란이나 대본에 꼭 있어야 해요)"));
  if(c.reviews.length)out.push(h("div",{class:"chk review"},h("b",{},"직접 확인할 표현 "+c.reviews.length+"건"),hitList(c.reviews)));
  if(!out.length)out.push(h("div",{class:"chk ok"},h("b",{},"금지 표현 없음"),"글자 검사는 통과했어요. 화면·썸네일·전체 인상은 직접 봐 주세요."));
  return out}
function card(r){const v=last(r),src=blob(v.asset),rd=v.round||1,need=r.status==="검토 대기"||r.status==="최종 확인",c=check(r);
  const vid=src?h("video",{src,controls:true,playsinline:true,preload:"metadata"}):h("div",{class:"empty",css:{padding:"40px 16px","text-align":"center"}},"영상 파일을 기다려요");
  const ta=h("textarea",{maxlength:"600",placeholder:"예: 0:05 '혈압에 좋다'는 말 빼기","aria-label":"고칠 점"});ta.value=txt[r.id]||"";ta.addEventListener("input",e=>{txt[r.id]=e.target.value});
  const add=s=>{txt[r.id]=(ta.value.trim()?ta.value.trim()+"\n":"")+s;ta.value=txt[r.id];ta.focus()};
  const mi=h("input",{type:"text",maxlength:"200",placeholder:"의견 (선택)","aria-label":"결정 의견",value:memo[r.id]||"",on:{input(e){memo[r.id]=e.target.value}}});
  const sc=h("textarea",{"aria-label":"대본",css:{"min-height":"120px"}});sc.value=r.script||"";
  const blocked=c.blocks.length||c.miss.length||c.none,s=seen[r.id]||(seen[r.id]={a:false,b:false});
  const okBtn=h("button",{class:"btn main",type:"button",disabled:!db||blocked||!(s.a&&s.b),on:{click:e=>decide(e,r,"승인")}},"승인");
  const tick=(k,t)=>h("label",{},h("input",{type:"checkbox",checked:s[k],on:{change(e){s[k]=e.target.checked;okBtn.disabled=!db||blocked||!(s.a&&s.b)}}}),t);
  return h("article",{class:"rv"+(need?" hot":"")},vid,h("div",{class:"bd"},
    h("div",{class:"mt"},h("span",{class:"pill"},rd>1?rd+"차 수정본":"1차 샘플"),r.kind||"정보 영상",r.made?"· "+when(r.made):"",h("span",{css:{"margin-left":"auto"},class:"pill "+(RS[r.status]||"")},r.status)),
    h("p",{class:"tt"},r.title||r.file||"제목 없음"),
    need||r.status==="수정 요청"?checkBox(r,c):null,
    h("details",{},h("summary",{},"대본 보기·고치기"),sc,h("p",{class:"meta"},"건강기능식품 라벨의 인정 문구를 그대로 읽는 줄에는 "+LABEL+" 을 붙이면 차단 대신 '직접 확인'으로 바뀌어요."),
      h("button",{class:"btn",type:"button",disabled:!db,on:{click:e=>set(e,r,{script:sc.value},"대본을 저장하고 다시 검사했어요")}},"대본 저장하고 다시 검사")),
    (r.requests||[]).length?h("ul",{class:"req"},r.requests.map(q=>h("li",{},q.text,h("small",{}," · "+(q.round||1)+"차 · "+when(q.at))))):null,
    need?[ta,h("div",{class:"acts"},src?h("button",{type:"button",class:"btn",on:{click(){add(mmss(vid.currentTime||0)+" ")}}},"지금 장면 시각"):null,RQ.map(q=>h("button",{type:"button",class:"btn",on:{click(){add(q)}}},q))),
      h("div",{class:"acts"},h("button",{class:"btn",type:"button",disabled:!db,on:{click:e=>ask(e,r)}},"고칠 점 보내기")),
      h("div",{class:"ck"},tick("a","영상을 끝까지 봤고, 화면·썸네일에 효능처럼 보이는 것이 없어요"),tick("b","AI로 만든 의사·약사 같은 인물이 없고, 수수료·AI 표시가 화면에 있어요")),
      mi,h("div",{class:"acts"},okBtn,h("button",{class:"btn bad",type:"button",disabled:!db,on:{click:e=>decide(e,r,"비승인")}},"비승인")),
      blocked?h("p",{class:"meta"},"차단 표현이나 빠진 고지를 고치면 승인 단추가 켜져요."):null]:null,
    r.status==="수정 요청"||r.status==="수정 중"?h("details",{},h("summary",{},"수정본 직접 올리기"),h("input",{type:"file",accept:"video/*","aria-label":"수정본 영상",disabled:!assets||upBusy,on:{change(e){const f=e.target.files[0];if(f)upload(f,{script:sc.value},r)}}})):null,
    r.status==="승인"||r.status==="비승인"?h("p",{class:"mt"},r.status+(r.decidedAt?" · "+when(r.decidedAt):"")+(r.memo?" · "+r.memo:"")):null))}
function render(){const app=document.getElementById("app"),L=(RV||[]).slice().sort((a,b)=>(b.made||0)-(a.made||0));
  const G={"볼 것":r=>r.status==="검토 대기"||r.status==="최종 확인","고치는 중":r=>r.status==="수정 요청"||r.status==="수정 중","끝난 것":r=>r.status==="승인"||r.status==="비승인","전체":()=>true};
  const S=L.filter(G[F]),stuck=L.filter(r=>G["볼 것"](r)&&check(r).blocks.length).length,meta={title:"",kind:"정보 영상",script:"",desc:""};
  const live=h("div",{});const ts=h("textarea",{placeholder:"대본을 붙여 넣으면 바로 검사해요","aria-label":"대본",css:{"min-height":"120px"},on:{input(e){meta.script=e.target.value;live.replaceChildren(...[checkBox({},check({script:meta.script,title:meta.title,desc:meta.desc,product:meta.kind==="상품 영상"}))].flat())}}});
  app.replaceChildren(
    h("div",{class:"figs"},[[L.filter(G["볼 것"]).length+"편","볼 것","hot"],[stuck+"편","차단 표현 있음",stuck?"hot":""],[L.filter(G["고치는 중"]).length+"편","고치는 중"]].map(([n,t,c])=>h("div",{class:c||null},h("b",{},n),t))),
    h("div",{class:"chips",role:"group","aria-label":"거르기"},Object.keys(G).map(k=>h("button",{type:"button","aria-pressed":F===k?"true":"false",on:{click(){F=k;render()}}},k+" "+L.filter(G[k]).length))),
    !RV?h("p",{class:"empty"},err||(db?"영상을 불러오고 있어요.":"클로드에 로그인해서 열면 검수할 영상이 보여요. 아래 대본 검사는 지금도 쓸 수 있어요.")):
    S.length?h("div",{class:"rvs"},S.map(card)):h("p",{class:"empty"},F==="볼 것"?"지금 볼 영상이 없어요.":"해당하는 영상이 없어요."),
    h("section",{class:"up"},h("h2",{css:{"font-size":"20px"}},"대본 검사 · 영상 올리기"),h("p",{class:"meta"},"대본만 넣어 미리 검사하거나, 영상을 같이 올려 검수 목록에 넣을 수 있어요. 영상은 32MB까지."),
      h("div",{class:"row"},h("input",{type:"text",maxlength:"120",placeholder:"영상 제목","aria-label":"영상 제목",on:{input(e){meta.title=e.target.value;ts.dispatchEvent(new Event("input"))}}}),
        h("select",{"aria-label":"영상 종류",on:{change(e){meta.kind=e.target.value;ts.dispatchEvent(new Event("input"))}}},h("option",{},"정보 영상"),h("option",{},"상품 영상"))),
      ts,h("textarea",{placeholder:"설명란 (상품 영상은 수수료 고지 등 필수 문구 포함)","aria-label":"설명란",on:{input(e){meta.desc=e.target.value;ts.dispatchEvent(new Event("input"))}}}),live,
      h("input",{type:"file",accept:"video/*","aria-label":"영상 파일",disabled:!assets||!db||upBusy,on:{change(e){const f=e.target.files[0];if(f)upload(f,meta,null)}}}),
      upBusy?h("p",{class:"meta"},"올리는 중이에요…"):null),
    h("p",{class:"note"},"검사 규칙 "+RULES.length+"개. 통과해도 합법이라는 뜻은 아니에요. 정보 영상과 상품 영상은 따로 만들고, 상품 영상은 사실 정보나 라벨 문구만 쓰세요. 이 화면은 법률 자문이나 의학적 조언이 아니에요."))}
async function start(){render();
  try{db=window.claude?.use?await window.claude.use("db"):null}catch{db=null}
  try{assets=window.claude?.use?await window.claude.use("assets"):null}catch{assets=null}
  if(!db){render();return}
  const late=setTimeout(()=>{if(!RV){RV=[];err="";render()}},10000);
  db.collection("reviews").onSnapshot(s=>{clearTimeout(late);err="";RV=s.docs.map(d=>({requests:[],videos:[],...d.data(),id:d.id}));soft()},()=>{clearTimeout(late);RV=RV||[];err="영상을 불러오지 못했어요. 페이지를 새로 열어 주세요.";render()})}
start();
</script></body></html>'''
open('index.html','w',encoding='utf-8').write(html.replace('__RULES__',rules))

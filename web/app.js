const times={"1":"08:15 – 09:35","2":"09:45 – 11:05","3":"11:35 – 12:55","4":"13:05 – 14:25","5":"14:40 – 16:00","6":"16:10 – 17:10","7":"17:15 – 18:15"};
let schedule=[],selected=0;
const $=id=>document.getElementById(id);
const theme=$("theme");const saved=localStorage.getItem("schedule-theme")||"aurora";theme.value=saved;document.body.dataset.theme=saved;
theme.addEventListener("change",()=>{document.body.dataset.theme=theme.value;localStorage.setItem("schedule-theme",theme.value)});
function escapeHtml(s){return String(s??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]))}
function render(){
 const nav=$("days"),list=$("lessons");nav.innerHTML="";
 if(!schedule.length){list.innerHTML='<div class="empty">Пока расписание не опубликовано. Попробуй обновить позже.</div>';return}
 schedule.forEach((day,i)=>{const b=document.createElement("button");b.className="day-chip"+(i===selected?" active":"");b.textContent=day.title||day.date;b.onclick=()=>{selected=i;render()};nav.append(b)});
 const day=schedule[selected];$("day-heading").innerHTML='<h3>'+escapeHtml(day.date||day.title)+'</h3><span>'+day.lessons.length+' '+word(day.lessons.length)+'</span>';$("count").textContent="КПиАС · группа 28";
 if(!day.lessons.length){list.innerHTML='<div class="empty">На этот день занятий нет</div>';return}
 list.innerHTML=day.lessons.map(l=>'<article class="lesson"><div class="number">'+escapeHtml(l.number)+'</div><div class="details"><div class="time">'+escapeHtml(l.time||times[l.number]||("ЗАНЯТИЕ "+l.number))+'</div><div class="description">'+escapeHtml(l.details)+'</div></div></article>').join("");
}
function word(n){return n%10===1&&n%100!==11?"пара":n%10>=2&&n%10<=4&&!(n%100>=12&&n%100<=14)?"пары":"пар"}
async function load(){ $("status").textContent="Обновляю расписание…";$("refresh").disabled=true;try{const r=await fetch("./schedule-data.json?t="+Date.now(),{cache:"no-store"});if(!r.ok)throw Error("HTTP "+r.status);const data=await r.json();if(!Array.isArray(data.days)||!data.days.length)throw Error("Нет данных");schedule=data.days;selected=Math.min(selected,schedule.length-1);render();$("status").textContent="Расписание загружено";$("updated").textContent=data.updated||"—";}catch(e){$("status").textContent=navigator.onLine?"Не удалось загрузить расписание":"Нет подключения к интернету";if(!schedule.length)$("lessons").innerHTML='<div class="empty">Расписание пока недоступно. Проверь подключение и нажми ↻.</div>'}finally{$("refresh").disabled=false}}
$("refresh").addEventListener("click",load);load();
if("serviceWorker"in navigator)window.addEventListener("load",()=>navigator.serviceWorker.register("./sw.js").catch(()=>{}));
let deferredPrompt;window.addEventListener("beforeinstallprompt",e=>{e.preventDefault();deferredPrompt=e;const hint=$("install-hint");hint.innerHTML='<strong>Установить приложение</strong><button id="install" class="day-chip active">Добавить на главный экран</button>';document.getElementById("install").onclick=async()=>{deferredPrompt.prompt();deferredPrompt=null}});

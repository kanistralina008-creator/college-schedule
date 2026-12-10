import json, re, datetime, requests
from bs4 import BeautifulSoup
url="https://www.kpias.ru/raspisanie/cg48.htm"
r=requests.get(url,headers={"User-Agent":"Mozilla/5.0 MyCollegeSchedule/2.2"},timeout=30)
r.raise_for_status()
r.encoding=r.apparent_encoding or "windows-1251"
soup=BeautifulSoup(r.text,"html.parser")
date_rx=re.compile(r"\b\d{2}\.\d{2}\.\d{4}\b")
weekday_rx=re.compile(r"(?i)\b(пн|вт|ср|чт|пт|сб|вс)(?:[-–]\d)?\b")
days=[]; current_date=""; current_title=""; lessons=[]
def finish():
    if current_date or lessons:
        days.append({"date":current_date,"title":current_title or current_date,"lessons":list(lessons)})
    lessons.clear()
for row in soup.select("table tr"):
    cells=row.select("th,td")
    if not cells: continue
    texts=[c.get_text(" ",strip=True) for c in cells]
    joined=re.sub(r"\s+"," "," ".join(texts)).strip()
    dm=date_rx.search(joined)
    if dm:
        if current_date or lessons: finish()
        current_date=dm.group(0); wm=weekday_rx.search(joined); current_title=wm.group(0).upper() if wm else current_date
        continue
    wm=weekday_rx.search(joined)
    if wm and (len(cells)<=3 or re.match(r"(?i)\s*(пн|вт|ср|чт|пт|сб|вс).*",texts[0] if texts else "")):
        current_title=wm.group(0).upper()
    pair_index=next((i for i,t in enumerate(texts) if re.fullmatch(r"\d{1,2}",t.strip())), -1)
    if pair_index<0: continue
    pair=texts[pair_index].strip()
    if not 1<=int(pair)<=12: continue
    detail="\n".join(t for t in texts[pair_index+1:] if t.strip() and not re.fullmatch(r"\d{1,2}",t.strip())).strip()
    if not detail: continue
    tm=re.search(r"\b\d{1,2}[:.]\d{2}\s*[-–]\s*\d{1,2}[:.]\d{2}\b",detail)
    lessons.append({"number":pair,"time":tm.group(0) if tm else "","details":detail})
finish()
days=[d for d in days if d["lessons"]]
if not days: raise SystemExit("Не удалось распознать расписание — не перезаписываю данные")
out={"updated":datetime.datetime.now(datetime.timezone.utc).astimezone().strftime("%d.%m.%Y %H:%M"),"days":days}
with open("web/schedule-data.json","w",encoding="utf-8") as f: json.dump(out,f,ensure_ascii=False,indent=2)
print("Saved",len(days),"days")

"""Builds the bundled offline assets (app/src/main/assets/data) from public sources.

Sources (downloaded from GitHub):
  - Quran text (KFGQPC Hafs) & Saheeh International translation: github.com/fawazahmed0/quran-api
  - Tafsir Al-Muyassar: github.com/spa5k/tafsir_api
  - Sahih al-Bukhari (Arabic + English): github.com/AhmedBaset/hadith-json
Set D to the folder holding the downloaded JSON files, then run: python3 prepare_data.py
"""
import json, re, glob, sys
import os
D=sys.argv[1] if len(sys.argv)>1 else 'downloads'
OUT=os.path.join(os.path.dirname(__file__),'..','app','src','main','assets','data')
DIAC=re.compile('[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]')
def plain(s):
    s=DIAC.sub('',s)
    for a in 'ٱإأآ': s=s.replace(a,'ا')
    return s.replace('ة','ه').replace('ى','ي')
info=json.load(open(f'{D}/info.json'))
hafs={(v['chapter'],v['verse']):v['text'] for v in json.load(open(f'{D}/hafs.json'))['quran']}
en={(v['chapter'],v['verse']):v['text'] for v in json.load(open(f'{D}/en.json'))['quran']}
taf={}
for f in glob.glob(f'{D}/tafsir/*.json'):
    for t in json.load(open(f)): taf[(t['surah'],t['ayah'])]=t['text'].strip()
surahs=[]
with open(f'{OUT}/quran.jsonl','w') as q:
    for ch in info['chapters']:
        n=ch['chapter']
        surahs.append(dict(number=n,nameArabic=ch['arabicname'].replace('سُوْرَةُ','').strip(),nameEnglish=ch['name'],nameTranslation=ch['englishname'],revelation=ch['revelation'],ayahCount=len(ch['verses'])))
        for v in ch['verses']:
            a=v['verse']; t=hafs[(n,a)]
            q.write(json.dumps(dict(s=n,a=a,j=v['juz'],p=v['page'],sj=bool(v['sajda']),ar=t,pl=plain(t),en=en[(n,a)],tf=taf.get((n,a),'')),ensure_ascii=False)+'\n')
json.dump(surahs,open(f'{OUT}/surahs.json','w'),ensure_ascii=False)
b=json.load(open(f'{D}/bukhari.json'))
cnt={}
for h in b['hadiths']: cnt[h['chapterId']]=cnt.get(h['chapterId'],0)+1
json.dump([dict(id=c['id'],ar=c['arabic'],en=c['english'],count=cnt.get(c['id'],0)) for c in b['chapters']],open(f'{OUT}/bukhari_books.json','w'),ensure_ascii=False)
with open(f'{OUT}/bukhari.jsonl','w') as o:
    for h in b['hadiths']:
        ar=h['arabic'].strip(); e=h.get('english') or {}
        o.write(json.dumps(dict(id=h['id'],n=h['idInBook'],b=h['chapterId'],ar=ar,pl=plain(ar),nr=(e.get('narrator') or '').strip(),en=re.sub(r'\s+',' ',(e.get('text') or '')).strip()),ensure_ascii=False)+'\n')
print(len(surahs), sum(s['ayahCount'] for s in surahs), len(b['hadiths']))

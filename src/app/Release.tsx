'use client';
import {useState,useRef,useEffect} from 'react';
import {Globe,BookOpen,Download,FileText,FileArchive,ShieldCheck,Copy,Check,X,Menu,ArrowUpLeft,ChevronDown} from 'lucide-react';

type Artifact={name:string;size:number;sha:string};
function Android(){return <svg width="34" height="34" viewBox="0 0 32 32" fill="currentColor" aria-hidden><path d="M2 23a14 14 0 0128 0Z"/><path d="M9 12 5 5m18 7 4-7" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round"/><circle cx="10" cy="17" r="1.6" fill="#10272a"/><circle cx="22" cy="17" r="1.6" fill="#10272a"/></svg>}
export default function Release({files}:{files:Artifact[]}){
 const [en,lang]=useState(false),[open,menu]=useState(false),[active,section]=useState(false),[modal,show]=useState(''),[copied,copy]=useState('');
 const ref=useRef<HTMLDialogElement>(null);
 const t=(a:string,b:string)=>en?b:a;
 const apk=files.find(f=>f.name.endsWith('.apk')),zip=files.find(f=>f.name.endsWith('.zip')),report=files.find(f=>f.name.endsWith('.md'));
 const guide=t('دليل التثبيت','Installation guide'),verify=t('التحقق من سلامة الملفات','Verify file integrity'),tests=t('تقرير الاختبارات','Test report');
 function popup(s:string){menu(false);show(s);ref.current?.showModal()}
 useEffect(()=>{function scroll(){section(scrollY>40)}scroll();addEventListener('scroll',scroll);return()=>removeEventListener('scroll',scroll)},[]);
 async function clip(s:string){try{await navigator.clipboard.writeText(s);copy(s);setTimeout(()=>copy(''),2000)}catch{copy('manual')}}
 const cards=[{title:t('تطبيق أندرويد','Android app'),file:apk,tag:'APK',icon:<Android/>},{title:t('الكود المصدري','Source code'),file:zip,tag:'ZIP',icon:<FileArchive/>},{title:tests,file:report,tag:'MD',icon:<FileText/>}];
 return <main id="home" className="release" lang={en?'en':'ar'} dir={en?'ltr':'rtl'}>
 <header><div className="wrap topbar">
 <a href="#home" className="wordmark"><span className="radar"/><b dir="ltr">MIRSAD <i>AI</i></b></a>
 <nav className={open?'navopen':''} onClick={()=>menu(false)}><a href="#home" className={!active?'current':''}>{t('الرئيسية','Home')}</a><a href="#files" className={active?'current':''}>{t('ملفات الإصدار','Release files')}</a><button onClick={()=>popup(guide)}>{guide}</button>{report&&<a href={'/'+report.name} download>{tests}</a>}</nav>
 <button className="locale" onClick={()=>{lang(!en);menu(false)}}><Globe size={17}/>{t('English','العربية')}</button><button className="hamb" aria-label="Menu" onClick={()=>menu(!open)}>{open?<X/>:<Menu/>}</button>
 </div></header>
 <div className="wrap mast"><div className="art" role="img" aria-label={t('رسم لمساعد مرصاد','Mirsad assistant artwork')}/><div className="intro">
 <div className="version"><span/>{t('إصدار التقييم','Evaluation release')} <b dir="ltr">v0.2.1</b></div>
 <h1 dir="ltr">MIRSAD <i>AI</i></h1><h2>{t('مساعدك الذكي لنظام أندرويد','Your intelligent Android assistant')}</h2>
 <p>{t('مرصاد يفهم أوامرك الصوتية، ويقرأ عناصر الشاشة بإذنك، ويساعدك على تنفيذ المهام خطوة بخطوة.','Mirsad understands voice commands, reads screen elements with permission and helps you complete tasks step by step.')}</p>
 <div className="ctas">{apk&&<a className="apkLink" href={'/'+apk.name} download><Download size={21}/>{t('تحميل التطبيق','Download APK')}</a>}<button onClick={()=>popup(guide)}><BookOpen size={20}/>{guide}</button></div>
 </div></div>
 <section className="wrap files" id="files"><div className="heading"><h2>{t('ملفات الإصدار','Release files')}</h2><button onClick={()=>popup(verify)}><ShieldCheck size={19}/>{verify}</button></div>
 <div className="artifacts">{cards.map(({title,file,tag,icon})=>file&&<article key={tag}><div className="cardtop"><span className="tile">{icon}</span><div><h3>{title}</h3><small dir="ltr">{tag} <em>•</em> {file.size>1048576?(file.size/1048576).toFixed(2)+' MB':(file.size/1024).toFixed(1)+' KB'}</small></div><a className="down" download href={'/'+file.name} title={t('تحميل ','Download ')+file.name} aria-label={t('تحميل ','Download ')+title}><Download size={20}/></a></div>
 <div className="hash" dir="ltr"><span>SHA-256</span><code title={file.sha}>{file.sha.slice(0,9)}…{file.sha.slice(-7)}</code><button title={t('نسخ البصمة','Copy checksum')} aria-label={'Copy SHA-256 '+tag} onClick={async()=>{await clip(file.sha);if(!navigator.clipboard)popup(verify)}}>{copied===file.sha?<Check size={17}/>:<Copy size={16}/>}</button></div></article>)}</div>
 <details><summary><ShieldCheck size={19}/>{t('توقيع تقييمي • أندرويد 10 فأحدث','Evaluation signature • Android 10 or later')}<ChevronDown size={16}/></summary><p>{t('هذا إصدار اختبار بمفتاح مؤقت، وليس توقيع نشر دائم. لا يمكن تثبيته كتحديث فوق نسخة موقعة بمفتاح مختلف. راجع تقرير الاختبارات للقيود قبل الاستخدام.','This build uses a temporary signing key. It cannot update an installation with another signature. Review the test report before use.')}</p></details>
 <footer><b dir="ltr">MIRSAD AI · v0.2.1</b><a href="/assistant">{t('لوحة التخطيط المحلية','Local planning dashboard')}<ArrowUpLeft size={16}/></a></footer></section>
 <dialog ref={ref} onClick={e=>{if(e.target===ref.current)ref.current.close()}}><div className="inside"><div className="heading"><h2>{modal}</h2><button aria-label="Close" onClick={()=>ref.current?.close()}><X/></button></div>
 {modal===guide?<><p>{t('نسخة تقييم موقعة بمفتاح مؤقت. استخدم جهاز اختبار يعمل بنظام أندرويد 10 أو أحدث.','Temporarily signed evaluation. Use a test device running Android 10 or later.')}</p><ol><li>{t('نزّل ملف APK وقارن بصمة SHA-256 قبل فتحه.','Download the APK and compare its SHA-256 before opening.')}</li><li>{t('افتح الملف واتبع تعليمات مثبّت أندرويد. إذا اختلف توقيع نسخة سابقة، فلن يتاح التحديث المباشر.','Open the file and follow the Android installer. A prior version with a different signature cannot be updated directly.')}</li><li>{t('افتح مرصاد واختر اسم المساعد. جرّب «افتح الإعدادات» وراجع الخطة قبل التنفيذ.','Open Mirsad, choose a name and preview “Open Settings” before running.')}</li><li>{t('خدمة الوصول اختيارية للتحقق. يتطلب التعرف الصوتي المحلي أندرويد 12 وحزمة لغة متوافقة.','Accessibility is optional for verification. Offline speech requires Android 12 and supported language data.')}</li></ol></>:<><p>{t('قارن البصمة الكاملة للملف المنزّل باستخدام sha256sum أو Get-FileHash. إذا اختلفت، لا تفتح الملف.','Use sha256sum or Get-FileHash on the download. Do not open it if the full digest differs.')}</p>{files.map(f=><div key={f.name} className="full" dir="ltr"><button onClick={()=>clip(f.sha)}>{f.name}{copied===f.sha?<Check size={16}/>:<Copy size={16}/>}</button><code>{f.sha}</code></div>)}</>}
 {copied==='manual'&&<p>{t('حدد البصمة لنسخها يدوياً','Select the checksum to copy manually')}</p>}</div></dialog></main>
}

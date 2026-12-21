"use client";
import { useEffect, useRef, useState } from "react";
import {
  House,
  History,
  Layers3,
  BrainCircuit,
  ShieldCheck,
  Settings,
  Sun,
  Moon,
  Mic,
  ArrowUp,
  Keyboard,
  ArrowUpLeft,
  LayoutGrid,
  Globe,
  FileText,
  NotebookPen,
  ChevronLeft,
  Smartphone,
  Download,
  X,
  Menu,
  Check,
  Trash2,
  Pencil,
  LockKeyhole,
  Square,
  PanelRight,
  Plus,
  Search,
  Clock3,
  ChevronRight,
} from "lucide-react";
import Wave from "./Wave";
import Image from "next/image";
type Item = { title: string; body: string; time: number };
type Rec = {
  lang: string;
  processLocally: boolean;
  start(): void;
  abort(): void;
  onresult: (e: { results: { transcript: string }[][] }) => void;
  onerror: () => void;
  onend: () => void;
};
function summary(s: string) {
  const parts = s.split(/(?<=[.!?؟،؛])\s+|\n/).filter(Boolean);
  const words = (p: string) => p.toLowerCase().match(/[\p{L}\d]{3,}/gu) || [];
  const count = new Map<string, number>();
  for (const w of words(s)) count.set(w, (count.get(w) || 0) + 1);
  return parts
    .map((p, i) => ({
      p,
      i,
      score:
        words(p).reduce((n, w) => n + (count.get(w) || 0), 0) /
        Math.sqrt(p.length),
    }))
    .sort((a, b) => b.score - a.score)
    .slice(0, Math.min(3, Math.ceil(parts.length * 0.35)))
    .sort((a, b) => a.i - b.i)
    .map((f) => f.p)
    .join(" ");
}
export default function Dashboard({
  files,
}: {
  files: { name: string; size: number; sha: string }[];
}) {
  const [en, E] = useState(false),
    [light, L] = useState(false),
    [page, P] = useState(0),
    [menu, M] = useState(false),
    [compact, C] = useState(false),
    [text, T] = useState(""),
    [dialog, D] = useState(-1),
    [draft, F] = useState(""),
    [result, R] = useState<Item>(),
    [memory, B] = useState<Item[]>([]),
    [logs, H] = useState<Item[]>([]),
    [keep, K] = useState(false),
    [live, V] = useState(false),
    [query, Q] = useState(""),
    [edit, J] = useState<number>(),
    [error, Z] = useState("");
  const speech = useRef<Rec | null>(null),
    modal = useRef<HTMLDialogElement>(null);
  const t = (ar: string, eng: string) => (en ? eng : ar);
  const nav = [
      t("الرئيسية", "Home"),
      t("سجل المهام", "Task history"),
      t("المهارات", "Skills"),
      t("الذاكرة", "Memory"),
      t("مركز الأمان", "Security"),
      t("الإعدادات", "Settings"),
      t("تطبيق أندرويد", "Android app"),
    ],
    icons = [
      House,
      History,
      Layers3,
      BrainCircuit,
      ShieldCheck,
      Settings,
      Smartphone,
    ];
  const labels = [
    t("فتح تطبيق", "Open app"),
    t("بحث في الويب", "Web search"),
    t("تلخيص نص", "Summarize"),
    t("حفظ ملاحظة", "Save note"),
  ];
  const hints = [
    t("معاينة خطة الفتح", "Preview launch plan"),
    t("البحث عبر Google", "Search with Google"),
    t("استخراج أهم الجمل", "Extract key sentences"),
    t("إضافة إلى الذاكرة", "Add to memory"),
  ];
  const apps = en
    ? ["WhatsApp", "Chrome", "YouTube", "Settings", "Maps", "Calendar"]
    : ["واتساب", "كروم", "يوتيوب", "الإعدادات", "الخرائط", "التقويم"];
  function persist(key: string, data: unknown) {
    try {
      localStorage.setItem("mirsad-" + key, JSON.stringify(data));
    } catch {
      Z(t("تعذر الحفظ في هذا المتصفح", "Browser storage unavailable"));
    }
  }
  useEffect(() => {
    try {
      const get = (k: string) =>
        JSON.parse(localStorage.getItem("mirsad-" + k) || "null");
      E(!!get("en"));
      L(!!get("light"));
      B(get("notes") || []);
      H(get("logs") || []);
      K(!!get("keep"));
    } catch {
      Z("Storage unavailable");
    }
  }, []);
  useEffect(() => {
    document.documentElement.dir = en ? "ltr" : "rtl";
    document.documentElement.lang = en ? "en" : "ar";
  }, [en]);
  useEffect(() => {
    if (dialog >= 0) modal.current?.showModal();
    else modal.current?.close();
  }, [dialog]);
  useEffect(() => () => speech.current?.abort(), []);
  function stop() {
    const r = speech.current;
    speech.current = null;
    r?.abort();
    V(false);
  }
  function go(i: number) {
    stop();
    P(i);
    Q("");
    M(false);
    D(-1);
    window.scrollTo(0, 0);
  }
  function show(
    body: string,
    title = t("لوحة مرصاد", "Mirsad dashboard"),
    log = false,
  ) {
    const row = { title, body, time: Date.now() };
    R(row);
    D(4);
    if (log && keep) {
      const next = [row, ...logs].slice(0, 50);
      persist("logs", next);
      H(next);
    }
  }
  function start(i: number, s = "", id?: number) {
    stop();
    F(s);
    J(id);
    D(i);
  }
  function voice() {
    if (live) {
      stop();
      return;
    }
    const fail = () => {
      stop();
      show(
        t(
          "تعذّر بدء التعرّف الصوتي المحلي. تأكد من إذن الميكروفون وتوفر حزمة اللغة في متصفحك أو استخدم الكتابة. لم ننتقل إلى خدمة سحابية.",
          "On-device speech unavailable. Check microphone permission and browser language pack or type instead. No cloud fallback.",
        ),
        t("الميكروفون", "Microphone"),
      );
    };
    try {
      const win = window as unknown as Record<string, new () => Rec>;
      const Speech = win.SpeechRecognition || win.webkitSpeechRecognition;
      if (!Speech) return fail();
      const r = new Speech();
      if (!("processLocally" in r)) return fail();
      speech.current = r;
      r.processLocally = true;
      r.lang = en ? "en-US" : "ar-SA";
      r.onresult = (e) => {
        if (r === speech.current) {
          T(e.results[0][0].transcript);
          stop();
        }
      };
      r.onerror = () => {
        if (r === speech.current) fail();
      };
      r.onend = () => {
        if (r === speech.current) {
          speech.current = null;
          V(false);
        }
      };
      V(true);
      r.start();
    } catch {
      fail();
    }
  }
  function run(i: number, s: string) {
    s = s.trim();
    if (!s) return;
    if (i === 0) {
      const index = apps.findIndex((a, j) =>
        [
          a,
          ["WhatsApp", "Chrome", "YouTube", "Settings", "Maps", "Calendar"][j],
          ["واتساب", "كروم", "يوتيوب", "الإعدادات", "الخرائط", "التقويم"][j],
        ].some((v) => v.toLowerCase() === s.toLowerCase()),
      );
      if (index < 0)
        return show(
          t("التطبيقات المدعومة: ", "Supported apps: ") + apps.join(" · "),
        );
      show(
        t(
          `١. التحقق من توفر ${apps[index]} وأن الهاتف غير مقفل.\n٢. فتح التطبيق بعد تأكيدك على الهاتف.\n٣. مقارنة حزمة النافذة النشطة بالهدف عند تفعيل إمكانية الوصول.\n\nهذه معاينة فقط. لا يوجد هاتف متصل بالمتصفح.`,
          `1. Check that ${apps[index]} is installed and the phone is unlocked.\n2. Launch after confirmation on your phone.\n3. Verify active package if Accessibility is enabled.\n\nPreview only. No phone connected.`,
        ),
        t("خطة الفتح: ", "Launch plan: ") + apps[index],
        true,
      );
    }
    if (i === 1) {
      window.open(
        "https://www.google.com/search?q=" + encodeURIComponent(s),
        "_blank",
        "noopener,noreferrer",
      );
      show(
        t(
          "طُلب فتح البحث في تبويب جديد. لا يمكن التحقق من النتائج هنا.",
          "Requested a new search tab. Results are not verified here.",
        ),
        labels[1],
        true,
      );
    }
    if (i === 2)
      show(
        summary(s),
        t("ملخص استخراجي محلي", "Local extractive summary"),
        true,
      );
    if (i === 3) {
      const row = { title: labels[3], body: s, time: Date.now() };
      const notes = [row, ...memory.filter((n) => n.time !== edit)];
      persist("notes", notes);
      B(notes);
      D(-1);
      go(3);
    }
    T("");
  }
  function submit() {
    stop();
    const match = text
      .trim()
      .match(
        /^([أا]فتح|open|ابحث عن|search for|لخص|لخّص|summarize|احفظ|save)\s+([\s\S]+)/i,
      );
    if (!match)
      return show(
        t(
          "جرّب: افتح واتساب، ابحث عن الطقس، لخّص ثم ألصق نصًا، أو احفظ ثم اكتب ملاحظتك. أوامر الهاتف هنا للمعاينة فقط.",
          "Try: Open WhatsApp, search for weather, summarize followed by text, or save followed by a note. Phone actions are previews only.",
        ),
        t("الأوامر المدعومة", "Supported commands"),
      );
    const i = /open|فتح/i.test(match[1])
      ? 0
      : /search|ابحث/i.test(match[1])
        ? 1
        : /لخ|summarize/i.test(match[1])
          ? 2
          : 3;
    if (i === 1 || i === 3) start(i, match[2]);
    else run(i, match[2]);
  }
  function toggleTheme() {
    persist("light", !light);
    L(!light);
  }
  function toggleLang() {
    persist("en", !en);
    E(!en);
  }
  const cards = (
    <div className="cards">
      {[LayoutGrid, Globe, FileText, NotebookPen].map((Icon, i) => (
        <button key={i} onClick={() => start(i)}>
          <span className={"tile c" + i}>
            <Icon />
          </span>
          <ArrowUpLeft className="arrow" size={18} />
          <b>{labels[i]}</b>
          <small>{hints[i]}</small>
        </button>
      ))}
    </div>
  );
  const list = page === 3 ? memory : logs;
  const entries = (
    <div className="entries">
      {!list.length ? (
        <div className="empty">
          {page === 3 ? <BrainCircuit /> : <Clock3 />}
          {page === 3
            ? t("لا توجد ملاحظات محفوظة", "No saved notes")
            : keep
              ? t("لا توجد مهام مسجلة بعد", "No tasks recorded yet")
              : t(
                  "سجل المهام معطّل لحماية خصوصيتك",
                  "Task history is off for privacy",
                )}
          {page !== 3 && !keep && (
            <button onClick={() => go(5)}>
              {t("إدارة السجل", "Manage history")}
            </button>
          )}
        </div>
      ) : (
        list
          .filter((n) =>
            (n.body + n.title).toLowerCase().includes(query.toLowerCase()),
          )
          .slice(0, page === 0 ? 3 : undefined)
          .map((n) => (
            <div key={n.time} className="row">
              <button
                className="entry"
                onClick={() => {
                  R(n);
                  D(4);
                }}
              >
                {page === 3 ? n.body : n.title}
                <small>
                  {new Date(n.time).toLocaleString(en ? "en" : "ar")}
                </small>
              </button>
              {page === 3 && (
                <button
                  aria-label={t("تعديل", "Edit")}
                  onClick={() => start(3, n.body, n.time)}
                >
                  <Pencil size={18} />
                </button>
              )}
              <button
                aria-label={t("حذف", "Delete")}
                onClick={() => {
                  R(n);
                  D(5);
                }}
              >
                <Trash2 size={18} />
              </button>
            </div>
          ))
      )}
      {list.length > 0 &&
        !list.some((n) =>
          (n.body + n.title).toLowerCase().includes(query.toLowerCase()),
        ) && <div className="empty">{t("لا توجد نتائج", "No results")}</div>}
    </div>
  );
  const Next = en ? ChevronRight : ChevronLeft;
  return (
    <div
      className={
        "shell " +
        (light ? "light " : "") +
        (compact ? "compact " : "") +
        (menu ? "opened" : "")
      }
      dir={en ? "ltr" : "rtl"}
    >
      {menu && (
        <button aria-label="Close" className="shade" onClick={() => M(false)} />
      )}
      <aside>
        <button className="brand" onClick={() => go(0)}>
          <Image
            unoptimized
            src="/brand/master.svg"
            alt=""
            width={57}
            height={57}
          />
          <span>
            مرصاد<small>MIRSAD AI</small>
          </span>
        </button>
        <nav>
          {nav.slice(0, 6).map((n, i) => {
            const Icon = icons[i];
            return (
              <div key={i}>
                {i === 4 && <hr />}
                <button
                  title={n}
                  className={page === i ? "selected" : ""}
                  onClick={() => go(i)}
                >
                  <Icon />
                  <span>{n}</span>
                </button>
              </div>
            );
          })}
        </nav>
        <div className="bottom">
          <button className="android" title={nav[6]} onClick={() => go(6)}>
            <Smartphone />
            <span>
              {nav[6]}
              <small>MIRSAD AI v0.2.1</small>
            </span>
            <Next size={17} />
          </button>
        </div>
      </aside>
      <main>
        <header>
          <button
            className="desktop"
            aria-label="Sidebar"
            onClick={() => C(!compact)}
          >
            <PanelRight />
          </button>
          <button aria-label="Menu" className="mobile" onClick={() => M(true)}>
            <Menu />
          </button>
          <h1>{page === 0 ? t("لوحة التحكم", "Dashboard") : nav[page]}</h1>
          <button className="releaseLink" aria-label={nav[6]} onClick={()=>go(6)}>
            <Download size={17}/><span>{t("ملفات الإصدار","Downloads")}</span>
          </button>
          <button className="status" onClick={() => go(4)}>
            <i />
            {t("وضع محلي", "Local mode")}
          </button>
          <em />
          <button aria-label={t("تبديل المظهر", "Theme")} onClick={toggleTheme}>
            {light ? <Moon /> : <Sun />}
          </button>
          <button className="lang" onClick={toggleLang}>
            {en ? "ع" : "EN"}
          </button>
        </header>
        {error && (
          <button className="error" onClick={() => Z("")}>
            {error} ×
          </button>
        )}
        {page === 0 && (
          <section className="hero">
            <h2>
              {live
                ? t("أستمع إليك…", "Listening…")
                : t("كيف يمكنني مساعدتك؟", "How can I help you?")}
            </h2>
            <p>
              {live
                ? t("اضغط للإيقاف", "Tap to stop")
                : t(
                    "اضغط على الميكروفون أو اكتب أمرك",
                    "Tap the microphone or type a command",
                  )}
            </p>
            <div className="sound">
              <Wave live={live} />
              <div className="halo">
                <button
                  aria-label={
                    live ? t("إيقاف", "Stop") : t("الميكروفون", "Microphone")
                  }
                  className="mic"
                  onClick={voice}
                >
                  {live ? <Square /> : <Mic />}
                </button>
              </div>
            </div>
            <form
              className="command"
              onSubmit={(e) => {
                e.preventDefault();
                submit();
              }}
            >
              <Keyboard size={23} />
              <input
                value={text}
                onChange={(e) => T(e.target.value)}
                placeholder={t("اكتب أمرك هنا…", "Type your command…")}
                maxLength={8000}
              />
              <button aria-label={t("إرسال", "Submit")}>
                <ArrowUp />
              </button>
            </form>
          </section>
        )}
        <article>
          {(page === 0 || page === 2) && (
            <>
              <div className="sectionTitle">
                <h3>{t("أوامر سريعة", "Quick commands")}</h3>
                {page === 0 && (
                  <button onClick={() => go(2)}>
                    {t("كل المهارات", "All skills")}
                    <Next />
                  </button>
                )}
              </div>
              {cards}
              {page === 2 && (
                <p>
                  {t(
                    "خطط فتح التطبيقات للمعاينة فقط. التلخيص والحفظ محليان في المتصفح، والبحث يتطلب تأكيدًا خارجيًا.",
                    "Launch plans are previews. Notes and summaries stay in the browser. Web search requires confirmation.",
                  )}
                </p>
              )}
            </>
          )}
          {[0, 1, 3].includes(page) && (
            <>
              <div className="sectionTitle">
                <h3>
                  {page === 3
                    ? nav[3]
                    : page === 1
                      ? nav[1]
                      : t("المهام الأخيرة", "Recent tasks")}
                </h3>
                {page === 0 ? (
                  <button onClick={() => go(1)}>
                    {t("عرض الكل", "View all")}
                    <Next />
                  </button>
                ) : page === 3 ? (
                  <button onClick={() => start(3)}>
                    <Plus />
                    {labels[3]}
                  </button>
                ) : null}
              </div>
              {page !== 0 && (
                <label className="filter">
                  <Search size={18} />
                  <input
                    placeholder={t("بحث…", "Search…")}
                    value={query}
                    onChange={(e) => Q(e.target.value)}
                  />
                </label>
              )}
              {entries}
            </>
          )}
          {page === 4 && (
            <div className="panel">
              <LockKeyhole />
              <h3>{t("المعالجة المحلية", "Local processing")}</h3>
              <p>
                {t(
                  "هذه لوحة مرافقة مستقلة، لا تتصل بهاتفك ولا ترى شاشته. تُفسّر الأوامر بقواعد محلية، ويُشترط دعم المتصفح للتعرّف الصوتي على الجهاز. لا نستخدم نموذجًا سحابيًا.",
                  "Independent companion, no phone or screen access. Local rules parse commands. Voice requires browser on-device recognition. No cloud model.",
                )}
              </p>
              <h3>{t("حدود البيانات", "Data boundaries")}</h3>
              <p>
                {t(
                  "يُفتح بحث Google بعد تأكيدك فقط. الملاحظات والسجل الاختياري محفوظان محليًا دون تشفير في هذا المتصفح. لا تدخل أسرارًا.",
                  "Google search opens only after confirmation. Notes and optional history use unencrypted browser storage. Do not enter secrets.",
                )}
              </p>
              <button className="primary" onClick={() => go(5)}>
                {nav[5]}
              </button>
            </div>
          )}
          {page === 5 && (
            <div className="panel">
              {[
                [
                  t("اللغة", "Language"),
                  en ? "العربية" : "English",
                  toggleLang,
                ],
                [
                  t("المظهر", "Theme"),
                  light ? t("فاتح", "Light") : t("داكن", "Dark"),
                  toggleTheme,
                ],
                [
                  t("حفظ آخر 50 نتيجة محليًا", "Save last 50 results locally"),
                  keep ? t("مفعّل", "On") : t("معطّل", "Off"),
                  () => {
                    persist("keep", !keep);
                    K(!keep);
                  },
                ],
              ].map(([a, b, fn], i) => (
                <button className="setting" key={i} onClick={fn as () => void}>
                  {a as string}
                  <strong>{b as string}</strong>
                </button>
              ))}
              <p>
                {t(
                  "قد تتضمن النتائج ملخصات نصوص. التعطيل لا يمسح السجل السابق.",
                  "Results may contain text summaries. Turning off does not clear past history.",
                )}
              </p>
              <button onClick={() => D(6)}>
                {t("مسح سجل المهام", "Clear task history")}
              </button>
            </div>
          )}
          {page === 6 && (
            <div className="panel">
              <Smartphone />
              <h3>MIRSAD AI · 0.2.1 · Android 10+</h3>
              <p>
                {t(
                  "مشروع Kotlin وJetpack Compose مستقل. نسخة Release موقّعة بمفتاح اختبار مؤقت وليست للإنتاج. لا يمكن تحديثها بمفتاح آخر. تم التحقق من بدء النشاط على محاكي Android 10 فقط، وليس على هاتف فعلي.",
                  "Native Kotlin and Jetpack Compose project. Release uses a temporary test key, not a production key. Updating with another key is not possible. Activity resumed on an Android 10 emulator only. No physical device testing.",
                )}
              </p>
              {files.map(f => (
                <div className="artifact" key={f.name}>
                  <a download href={"/"+f.name}>
                    <Download size={22}/>
                    <div><strong>{f.name.endsWith("apk") ? t("تطبيق أندرويد للتقييم", "Android evaluation build") : t("الشيفرة المصدرية الكاملة", "Full project source")}</strong>
                    <small dir="ltr">{f.name} · {(f.size/1048576).toFixed(2)} MB</small></div>
                  </a>
                  <details><summary>SHA-256</summary><code dir="ltr">{f.sha}</code></details>
                </div>
              ))}
              {files.length===0 && <p>{t("لم تُرفق حزم بهذا الخادم.","No builds attached to this server.")}</p>}
              <a className="setting" href="/MIRSAD-AI-ACCEPTANCE-REPORT.md" download><FileText size={19}/>{t("تقرير القبول والقيود","Acceptance report and limitations")}</a>
              <a
                className="setting"
                href="https://github.com/Dev-saged/MMIRSAD-AI"
                target="_blank"
                rel="noreferrer"
              >
                {t("المستودع الأصلي", "Original repository")}
                <ArrowUpLeft />
              </a>
            </div>
          )}
        </article>
      </main>
      <dialog
        ref={modal}
        onCancel={() => D(-1)}
        onClick={(e) => {
          if (e.target === modal.current) D(-1);
        }}
      >
        <div className="inside">
          <div className="sectionTitle">
            <h3>
              {dialog < 4
                ? labels[dialog]
                : dialog === 4
                  ? result?.title
                  : t("تأكيد الحذف", "Confirm deletion")}
            </h3>
            <button onClick={() => D(-1)} aria-label="Close">
              <X />
            </button>
          </div>
          {dialog === 0 ? (
            <>
              <p>
                {t(
                  "اختر تطبيقًا لمعاينة الخطة دون تنفيذها على الهاتف.",
                  "Choose an app to preview the plan without executing on a phone.",
                )}
              </p>
              <div className="choices">
                {apps.map((n) => (
                  <button key={n} onClick={() => run(0, n)}>
                    {n}
                  </button>
                ))}
              </div>
            </>
          ) : dialog > 0 && dialog < 4 ? (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                run(dialog, draft);
              }}
            >
              <textarea
                autoFocus
                rows={dialog === 1 ? 2 : 6}
                maxLength={8000}
                placeholder={hints[dialog]}
                value={draft}
                onChange={(e) => F(e.target.value)}
              />
              <p>
                {dialog === 1
                  ? t(
                      "سيتم إرسال عبارة البحث إلى Google في تبويب جديد.",
                      "Send this search to Google in a new tab.",
                    )
                  : dialog === 3
                    ? t(
                        "يُحفظ محليًا دون تشفير. لا تدخل أسرارًا.",
                        "Local, unencrypted. Do not add secrets.",
                      )
                    : t(
                        "يستخرج الجمل المهمة محليًا دون إعادة صياغتها.",
                        "Locally selects key sentences without rewriting.",
                      )}
              </p>
              <button disabled={!draft.trim()} className="primary">
                <Check size={18} />
                {dialog === 1
                  ? t("موافقة وبحث", "Confirm search")
                  : labels[dialog]}
              </button>
            </form>
          ) : dialog === 4 ? (
            <p>{result?.body}</p>
          ) : dialog >= 5 ? (
            <>
              <p>
                {dialog === 6
                  ? t("حذف كل المهام المسجلة؟", "Delete all task history?")
                  : t("حذف العنصر نهائيًا؟", "Delete permanently?")}
              </p>
              <button
                className="primary"
                onClick={() => {
                  const next =
                    dialog === 6
                      ? []
                      : list.filter((n) => n.time !== result?.time);
                  if (page === 3) {
                    persist("notes", next);
                    B(next);
                  } else {
                    persist("logs", next);
                    H(next);
                  }
                  D(-1);
                }}
              >
                {t("حذف", "Delete")}
              </button>
            </>
          ) : null}
        </div>
      </dialog>
    </div>
  );
}

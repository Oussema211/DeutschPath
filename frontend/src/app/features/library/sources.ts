import type { Cefr } from '../../core/api/models';
import type { Locale } from '../../core/i18n/i18n.service';

export type SourceKind = 'course' | 'listen' | 'read' | 'grammar' | 'dictionary' | 'exam' | 'life';

/** External site. Keep descriptions factual; check the link before adding or changing one. */
export interface Source {
  id: string;
  name: string;
  url: string;
  kind: SourceKind;
  from: Cefr;
  to: Cefr;
  text: Record<Locale, string>;
}

/** Links reviewed on 2027-01-01. */
export const SOURCES: readonly Source[] = [
  { id: 'nicos-weg', name: 'Nicos Weg (Deutsche Welle)', url: 'https://learngerman.dw.com/en/nicos-weg/c-36519789', kind: 'course', from: 'A0', to: 'A1',
    text: { fr: 'Cours vidéo pour débutants : l’histoire de Nico, avec exercices et pages de grammaire.', en: 'Video course for beginners: Nico’s story, with exercises and grammar pages.', ar: 'دروس فيديو للمبتدئين: حكاية نيكو، مع تمارين وصفحات قواعد.' } },
  { id: 'dw-learn', name: 'DW Learn German', url: 'https://learngerman.dw.com/en/learn-german/s-9528', kind: 'course', from: 'A1', to: 'B2',
    text: { fr: 'Tous les cours gratuits de la Deutsche Welle, de A1 à C1.', en: 'All the free Deutsche Welle courses, from A1 to C1.', ar: 'الدروس المجانية الكل متاع Deutsche Welle، من A1 لـ C1.' } },
  { id: 'vhs', name: 'vhs-Lernportal', url: 'https://www.vhs-lernportal.de/', kind: 'course', from: 'A1', to: 'B2',
    text: { fr: 'Cours en ligne des universités populaires allemandes. Site en allemand.', en: 'Online courses from Germany’s adult education centres. Site in German.', ar: 'دروس أونلاين متاع مراكز تعليم الكبار في ألمانيا. الموقع بالألمانية.' } },
  { id: 'goethe-practise', name: 'Goethe-Institut: Practise German', url: 'https://www.goethe.de/en/spr/ueb.html', kind: 'course', from: 'A0', to: 'B2',
    text: { fr: 'Exercices, vidéos, podcasts et jeux gratuits, classés par niveau.', en: 'Free exercises, videos, podcasts and games, sorted by level.', ar: 'تمارين، فيديوهات، بودكاست وألعاب مجانية حسب المستوى.' } },
  { id: 'easy-german', name: 'Easy German', url: 'https://www.youtube.com/@EasyGerman', kind: 'listen', from: 'A2', to: 'B2',
    text: { fr: 'Interviews dans la rue, à vitesse réelle, avec sous-titres allemands et anglais.', en: 'Street interviews at real speed, with German and English subtitles.', ar: 'حوارات في الشارع بالسرعة العادية، مع ترجمة ألمانية وإنجليزية.' } },
  { id: 'easy-german-podcast', name: 'Easy German Podcast', url: 'https://www.easygerman.org/podcast', kind: 'listen', from: 'B1', to: 'B2',
    text: { fr: 'Conversations sur l’Allemagne et le monde, avec des expressions expliquées.', en: 'Conversations about Germany and the world, with expressions explained.', ar: 'حوارات على ألمانيا والعالم، مع شرح العبارات.' } },
  { id: 'slow-german', name: 'Slow German', url: 'https://slowgerman.com/', kind: 'listen', from: 'A2', to: 'B2',
    text: { fr: 'Podcast gratuit parlé lentement, avec le texte pour suivre.', en: 'Free, slowly spoken podcast with the text to read along.', ar: 'بودكاست مجاني بالشويّة، مع النص باش تتبّع.' } },
  { id: 'dw-slow-news', name: 'Langsam gesprochene Nachrichten', url: 'https://learngerman.dw.com/de/langsam-gesprochene-nachrichten/s-60040332', kind: 'listen', from: 'B1', to: 'B2',
    text: { fr: 'L’actualité lue lentement par la Deutsche Welle, avec le texte. Niveau B2.', en: 'News read slowly by Deutsche Welle, with the text. B2 level.', ar: 'الأخبار مقرية بالشويّة من Deutsche Welle، مع النص. مستوى B2.' } },
  { id: 'tagesschau-easy', name: 'tagesschau in Einfacher Sprache', url: 'https://www.tagesschau.de/multimedia/sendung/tagesschau_in_einfacher_sprache', kind: 'listen', from: 'A2', to: 'B1',
    text: { fr: 'Le journal télévisé allemand en langage simple.', en: 'Germany’s TV news in simple language.', ar: 'نشرة الأخبار الألمانية بلغة ساهلة.' } },
  { id: 'logo', name: 'logo! (ZDF)', url: 'https://www.logo.de/', kind: 'listen', from: 'B1', to: 'B2',
    text: { fr: 'L’actualité expliquée aux jeunes : vidéos courtes et textes clairs.', en: 'News explained for young people: short videos and clear texts.', ar: 'الأخبار مشروحة للصغار: فيديوهات قصيرة ونصوص واضحة.' } },
  { id: 'maus', name: 'Die Seite mit der Maus (WDR)', url: 'https://www.wdrmaus.de/', kind: 'listen', from: 'A2', to: 'B1',
    text: { fr: 'L’émission culte pour enfants : comment fonctionnent les choses du quotidien.', en: 'The classic children’s show: how everyday things work.', ar: 'برنامج الصغار المشهور: كيفاش تخدم حاجات كل يوم.' } },
  { id: 'ard-sounds', name: 'ARD Sounds', url: 'https://www.ardsounds.de/', kind: 'listen', from: 'B2', to: 'B2',
    text: { fr: 'Radios, podcasts et livres audio des chaînes publiques allemandes.', en: 'Radio, podcasts and audiobooks from German public broadcasters.', ar: 'راديو، بودكاست وكتب مسموعة من القنوات العمومية الألمانية.' } },
  { id: 'nachrichtenleicht', name: 'nachrichtenleicht', url: 'https://www.nachrichtenleicht.de/', kind: 'read', from: 'A2', to: 'B1',
    text: { fr: 'L’actualité en allemand simple, par le Deutschlandfunk.', en: 'The news in simple German, by Deutschlandfunk.', ar: 'الأخبار بألمانية ساهلة، من Deutschlandfunk.' } },
  { id: 'top-thema', name: 'Top-Thema (Deutsche Welle)', url: 'https://learngerman.dw.com/de/top-thema/s-55861562', kind: 'read', from: 'B1', to: 'B1',
    text: { fr: 'Deux articles simples par semaine, en texte et audio, avec exercices.', en: 'Two simple articles a week, as text and audio, with exercises.', ar: 'زوز مقالات ساهلين في الجمعة، نص وصوت، مع تمارين.' } },
  { id: 'tagesschau', name: 'tagesschau.de', url: 'https://www.tagesschau.de/', kind: 'read', from: 'B2', to: 'B2',
    text: { fr: 'Le site d’information de la télévision publique, en allemand authentique.', en: 'The public broadcaster’s news site, in authentic German.', ar: 'موقع أخبار التلفزة العمومية، بالألمانية الحقيقية.' } },
  { id: 'gutenberg', name: 'Projekt Gutenberg', url: 'https://projekt-gutenberg.org/', kind: 'read', from: 'B2', to: 'B2',
    text: { fr: 'Grands classiques de la littérature allemande en texte intégral, gratuits.', en: 'Full texts of German literary classics, free.', ar: 'كلاسيكيات الأدب الألماني كاملة وبلاش.' } },
  { id: 'lingolia', name: 'Lingolia Deutsch', url: 'https://deutsch.lingolia.com/fr/', kind: 'grammar', from: 'A1', to: 'B2',
    text: { fr: 'Grammaire expliquée en français, avec exercices. Une partie est payante.', en: 'Grammar explained in French (English version available), with exercises. Some content is paid.', ar: 'قواعد مشروحة بالفرنسية مع تمارين. فمّا جزء بالخلاص.' } },
  { id: 'deutschakademie', name: 'DeutschAkademie', url: 'https://www.deutschakademie.de/en/learn-german-online/', kind: 'grammar', from: 'A1', to: 'B2',
    text: { fr: 'Entraîneur de grammaire en ligne gratuit.', en: 'Free online grammar trainer.', ar: 'تمارين قواعد أونلاين مجانية.' } },
  { id: 'schubert', name: 'Schubert-Verlag: Online-Aufgaben', url: 'https://www.schubert-verlag.de/aufgaben/', kind: 'grammar', from: 'A1', to: 'B2',
    text: { fr: 'Exercices en ligne d’un éditeur de manuels d’allemand.', en: 'Online exercises from a German textbook publisher.', ar: 'تمارين أونلاين من دار نشر كتب الألمانية.' } },
  { id: 'mein-deutschbuch', name: 'mein-deutschbuch.de', url: 'https://mein-deutschbuch.de/', kind: 'grammar', from: 'A2', to: 'B2',
    text: { fr: 'Explications de grammaire en allemand, avec exercices.', en: 'Grammar explanations in German, with exercises.', ar: 'شرح القواعد بالألمانية، مع تمارين.' } },
  { id: 'pons', name: 'PONS', url: 'https://en.pons.com/translate', kind: 'dictionary', from: 'A0', to: 'B2',
    text: { fr: 'Dictionnaire bilingue avec exemples et prononciation.', en: 'Bilingual dictionary with examples and pronunciation.', ar: 'قاموس بزوز لغات، مع أمثلة ونطق.' } },
  { id: 'verbformen', name: 'Verbformen', url: 'https://www.verbformen.com/', kind: 'dictionary', from: 'A1', to: 'B2',
    text: { fr: 'Conjugaison des verbes et déclinaison des noms et adjectifs.', en: 'Verb conjugation, noun and adjective declension.', ar: 'تصريف الأفعال والأسماء والصفات.' } },
  { id: 'linguee', name: 'Linguee', url: 'https://www.linguee.com/english-german', kind: 'dictionary', from: 'B1', to: 'B2',
    text: { fr: 'Traductions anglais-allemand montrées dans de vraies phrases.', en: 'English–German translations shown in real sentences.', ar: 'ترجمة إنجليزي-ألماني في جمل حقيقية.' } },
  { id: 'duden', name: 'Duden', url: 'https://www.duden.de/', kind: 'dictionary', from: 'B1', to: 'B2',
    text: { fr: 'Le dictionnaire de référence, entièrement en allemand.', en: 'The reference dictionary, entirely in German.', ar: 'القاموس المرجعي، الكل بالألمانية.' } },
  { id: 'dwds', name: 'DWDS', url: 'https://www.dwds.de/', kind: 'dictionary', from: 'B2', to: 'B2',
    text: { fr: 'Dictionnaire numérique de la langue allemande : sens, origine, usage.', en: 'Digital dictionary of German: meaning, origin and usage.', ar: 'قاموس رقمي للألمانية: المعنى، الأصل والاستعمال.' } },
  { id: 'goethe-tunis', name: 'Goethe-Institut Tunesien: Prüfungen', url: 'https://www.goethe.de/ins/tn/de/spr/prf.html', kind: 'exam', from: 'A1', to: 'B2',
    text: { fr: 'Examens Goethe en Tunisie : inscription et sujets d’entraînement. Les examens sont payants.', en: 'Goethe exams in Tunisia: registration and practice papers. Exams are paid.', ar: 'امتحانات Goethe في تونس: التسجيل ونماذج للتدريب. الامتحانات بالخلاص.' } },
  { id: 'osd', name: 'ÖSD', url: 'https://osd.at/', kind: 'exam', from: 'A1', to: 'B2',
    text: { fr: 'Examens d’allemand autrichiens, de A1 à C2 : dates et centres.', en: 'Austrian German exams from A1 to C2: dates and centres.', ar: 'امتحانات الألمانية النمساوية من A1 لـ C2: التواريخ والمراكز.' } },
  { id: 'telc', name: 'telc', url: 'https://www.telc.net/', kind: 'exam', from: 'A1', to: 'B2',
    text: { fr: 'Certificats d’allemand général et professionnel.', en: 'General and professional German certificates.', ar: 'شهادات الألمانية العامة والمهنية.' } },
  { id: 'testdaf', name: 'TestDaF', url: 'https://www.testdaf.de/', kind: 'exam', from: 'B2', to: 'B2',
    text: { fr: 'L’examen de langue pour étudier dans une université allemande.', en: 'The language exam for studying at a German university.', ar: 'امتحان اللغة باش تقرا في جامعة ألمانية.' } },
  { id: 'make-it', name: 'Make it in Germany', url: 'https://www.make-it-in-germany.com/en/', kind: 'life', from: 'A0', to: 'B2',
    text: { fr: 'Le portail du gouvernement allemand sur le visa, le travail et la vie sur place.', en: 'The German government’s portal on visas, work and daily life.', ar: 'بوابة الحكومة الألمانية على الفيزا والخدمة والعيشة غادي.' } },
  { id: 'anerkennung', name: 'Anerkennung in Deutschland', url: 'https://www.anerkennung-in-deutschland.de/html/en/index.php', kind: 'life', from: 'A0', to: 'B2',
    text: { fr: 'Faire reconnaître ton diplôme ou ton métier : portail officiel.', en: 'Getting your degree or profession recognised: official portal.', ar: 'معادلة الديبلوم ولا الصنعة متاعك: البوابة الرسمية.' } },
  { id: 'dw-beginners', name: 'DW Beginners', url: 'https://learngerman.dw.com/en/beginners/s-62078399', kind: 'course', from: 'A0', to: 'A1',
    text: { fr: 'Tous les cours de la Deutsche Welle pour commencer, à partir de l’alphabet.', en: 'All the Deutsche Welle courses for starting out, from the alphabet on.', ar: 'دروس Deutsche Welle الكل باش تبدا، من الحروف.' } },
  { id: 'deutschtrainer', name: 'Deutschtrainer (Deutsche Welle)', url: 'https://learngerman.dw.com/en/deutschtrainer/c-56705009', kind: 'course', from: 'A0', to: 'A2',
    text: { fr: 'Vocabulaire de base par thème, avec audio.', en: 'Basic vocabulary by topic, with audio.', ar: 'كلمات أساسية حسب الموضوع، بالصوت.' } },
  { id: 'loecsen', name: 'Loecsen', url: 'https://www.loecsen.com/fr/cours-allemand', kind: 'course', from: 'A0', to: 'A2',
    text: { fr: 'Cours gratuit de 79 leçons audio pour les premières phrases utiles.', en: 'Free course of 79 audio lessons for your first useful phrases.', ar: '79 درس بالصوت بلاش لأوّل جمل تنفعك.' } },
  { id: 'lingohut', name: 'LingoHut', url: 'https://www.lingohut.com/ar', kind: 'course', from: 'A0', to: 'A1',
    text: { fr: 'Leçons de vocabulaire gratuites avec audio. Interface en arabe, changeable.', en: 'Free vocabulary lessons with audio. Arabic interface, can be changed.', ar: 'دروس كلمات مجانية بالصوت، والموقع بالعربية.' } },
  { id: 'deutsch-lernen', name: 'deutsch-lernen.com', url: 'https://www.deutsch-lernen.com/learn-german-online/beginners/summary.php', kind: 'course', from: 'A0', to: 'A1',
    text: { fr: 'Leçons pour débutants avec exercices. Site en anglais.', en: 'Beginner lessons with exercises, in English.', ar: 'دروس للمبتدئين مع تمارين. الموقع بالإنقليزي.' } },
  { id: 'anja', name: 'Learn German with Anja', url: 'https://www.youtube.com/@LearnGermanwithAnja', kind: 'listen', from: 'A0', to: 'B1',
    text: { fr: 'Chaîne YouTube d’une professeure, expliquée en anglais.', en: 'A teacher’s YouTube channel, explained in English.', ar: 'قناة يوتيوب متاع أستاذة، الشرح بالإنقليزي.' } },
  { id: 'yourgermanteacher', name: 'YourGermanTeacher', url: 'https://www.youtube.com/@YourGermanTeacher', kind: 'listen', from: 'A0', to: 'B1',
    text: { fr: 'Chaîne YouTube de grammaire et de vocabulaire, leçon par leçon.', en: 'YouTube channel for grammar and vocabulary, lesson by lesson.', ar: 'قناة يوتيوب للقواعد والكلمات، درس بدرس.' } },
  { id: 'deutsch-pruefung', name: 'Deine Deutschprüfung (Deutsche Welle)', url: 'https://learngerman.dw.com/en/deine-deutschpr%C3%BCfung/s-68305661', kind: 'exam', from: 'A1', to: 'B2',
    text: { fr: 'Préparation aux examens d’allemand par la Deutsche Welle.', en: 'German exam preparation by Deutsche Welle.', ar: 'التحضير لامتحانات الألمانية من Deutsche Welle.' } },
  { id: 'goethe-uebungen', name: 'Goethe-Institut: Übungsmaterialien', url: 'https://www.goethe.de/ins/de/de/prf/exc.html', kind: 'exam', from: 'A1', to: 'B2',
    text: { fr: 'Sujets d’entraînement officiels et gratuits, de A1 à C2.', en: 'Free official practice papers, from A1 to C2.', ar: 'نماذج تدريب رسمية وبلاش، من A1 لـ C2.' } },
  { id: 'handbook', name: 'Handbook Germany', url: 'https://handbookgermany.de/en', kind: 'life', from: 'A0', to: 'B2',
    text: { fr: 'Logement, banque, travail et démarches, en plusieurs langues dont le français et l’arabe.', en: 'Housing, banking, work and paperwork, in several languages.', ar: 'السكنى، البنك، الخدمة والأوراق، ببرشا لغات منها العربية.' } },
];

const ORDER: readonly Cefr[] = ['A0', 'A1', 'A2', 'B1', 'B2'];

export function fitsLevel(s: Source, level: Cefr): boolean {
  const i = ORDER.indexOf(level);
  return ORDER.indexOf(s.from) <= i && i <= ORDER.indexOf(s.to);
}

/** Lower case without accents: "Größe" → "grosse" (same rule as the server search). */
export function fold(text: string): string {
  return text.trim().toLowerCase().normalize('NFD').replace(/\p{M}+/gu, '').replaceAll('ß', 'ss');
}

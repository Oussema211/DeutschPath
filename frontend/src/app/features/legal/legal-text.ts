import type { Locale } from '../../core/i18n/i18n.service';

export type LegalDoc = 'privacy' | 'terms';
export interface LegalText {
  title: string;
  intro: string;
  sections: { title: string; items: string[] }[];
}

/** Change this date whenever the text below changes. */
export const LEGAL_UPDATED = '2027-01-01';

/**
 * Describes what the software really does. Keep it in step with the code: retention
 * (AI_RETENTION_DAYS), DataExportController, account deletion, AI and payment providers.
 */
export const LEGAL: Record<LegalDoc, Record<Locale, LegalText>> = {
  privacy: {
    fr: {
      title: 'Confidentialité',
      intro: 'Cette page explique quelles données DeutschPath enregistre, pourquoi, et comment les récupérer ou les supprimer.',
      sections: [
        { title: 'Ce que nous enregistrons', items: [
          'Ton compte : e-mail, prénom, langue, objectifs, et un mot de passe chiffré de façon irréversible. Avec Google, nous gardons aussi un identifiant Google.',
          'Ton apprentissage : leçons, réponses, scores, mots révisés, erreurs fréquentes, temps d’étude et certificats.',
          'Tes échanges avec l’IA : messages au professeur, textes écrits et leurs corrections, et de courtes notes qui aident le professeur à te suivre.',
          'Tes examens blancs : réponses, textes écrits, transcription de tes réponses orales, corrections et résultats.',
          'Tes paiements : méthode, montant, référence et capture d’écran envoyée comme preuve.',
        ] },
        { title: 'L’intelligence artificielle', items: [
          'Le professeur IA, les corrections et la voix utilisent Google Gemini. Les textes et le son nécessaires sont envoyés à Google pour obtenir une réponse.',
          'Avant l’envoi des textes, les adresses e-mail, IBAN et longs numéros sont masqués. Pendant un appel vocal en direct, ta voix va directement à Google, sans ce masquage.',
          'Selon l’offre Google utilisée, Google peut se servir de ces contenus pour améliorer ses produits. N’écris et ne dis rien de sensible.',
          'DeutschPath ne conserve pas tes enregistrements vocaux. La transcription des appels avec le professeur est conservée avec tes messages.',
        ] },
        { title: 'Qui peut voir tes données', items: [
          'Les enseignants et administrateurs de DeutschPath voient ta progression. Les administrateurs voient aussi tes paiements.',
          'Nos prestataires techniques (hébergement, envoi d’e-mails, Google) traitent les données nécessaires à leur service.',
          'Toute personne qui a le code d’un certificat peut vérifier le nom, le niveau, le score et la date.',
          'Nous ne vendons pas tes données et n’affichons pas de publicité.',
        ] },
        { title: 'Durée de conservation', items: [
          'Les conversations avec le professeur et les textes corrigés sont supprimés automatiquement après une longue période sans utilisation (180 jours par défaut).',
          'Le reste est gardé tant que ton compte existe.',
        ] },
        { title: 'Cookies et stockage', items: [
          'Un cookie de connexion te garde connecté. Ton navigateur retient aussi le thème, la langue, tes records de jeux et tes sources enregistrées.',
          'Nous n’utilisons pas de cookie publicitaire ni d’outil de mesure d’audience. Les vidéos YouTube ou Vimeo et le bouton Google suivent les règles de ces services.',
        ] },
        { title: 'Tes droits', items: [
          'Dans « Mon profil », tu peux corriger tes informations, télécharger tes données et supprimer ton compte.',
          'La suppression est immédiate et définitive dans l’application. Des sauvegardes techniques peuvent subsister pendant une durée limitée.',
        ] },
      ],
    },
    en: {
      title: 'Privacy',
      intro: 'This page explains what data DeutschPath stores, why, and how to get it or delete it.',
      sections: [
        { title: 'What we store', items: [
          'Your account: email, first name, language, goals, and a password stored in a form that cannot be reversed. With Google sign-in we also keep a Google identifier.',
          'Your learning: lessons, answers, scores, revised words, frequent mistakes, study time and certificates.',
          'Your exchanges with the AI: messages to the teacher, texts you wrote with their corrections, and short notes that help the teacher follow you.',
          'Your mock exams: answers, texts you wrote, the transcript of your spoken answers, corrections and results.',
          'Your payments: method, amount, reference and the screenshot you send as proof.',
        ] },
        { title: 'Artificial intelligence', items: [
          'The AI teacher, corrections and voice use Google Gemini. The text and sound needed are sent to Google to get an answer.',
          'Before text is sent, email addresses, IBANs and long numbers are masked. During a live voice call your voice goes straight to Google, without this masking.',
          'Depending on the Google plan in use, Google may use this content to improve its products. Do not write or say anything sensitive.',
          'DeutschPath does not keep your voice recordings. The transcript of calls with the teacher is kept with your messages.',
        ] },
        { title: 'Who can see your data', items: [
          'DeutschPath teachers and administrators see your progress. Administrators also see your payments.',
          'Our technical providers (hosting, email delivery, Google) process the data their service needs.',
          'Anyone who has a certificate code can check the name, level, score and date.',
          'We do not sell your data or show advertising.',
        ] },
        { title: 'How long we keep it', items: [
          'Teacher conversations and corrected texts are deleted automatically after a long period without use (180 days by default).',
          'Everything else is kept as long as your account exists.',
        ] },
        { title: 'Cookies and storage', items: [
          'A sign-in cookie keeps you signed in. Your browser also remembers the theme, language, game records and saved sources.',
          'We use no advertising cookies and no audience tracking. YouTube or Vimeo videos and the Google button follow those services’ own rules.',
        ] },
        { title: 'Your rights', items: [
          'In “My profile” you can correct your information, download your data and delete your account.',
          'Deletion in the app is immediate and permanent. Technical backups may remain for a limited time.',
        ] },
      ],
    },
    ar: {
      title: 'الخصوصية',
      intro: 'الصفحة هذي تفسّر شنوّة المعطيات اللي يسجّلها DeutschPath، علاش، وكيفاش تاخذها ولا تفسّخها.',
      sections: [
        { title: 'شنوّة نسجّلو', items: [
          'الحساب متاعك: الإيميل، الاسم، اللغة، الأهداف، وكلمة السر مشفّرة بطريقة ما تترجّعش. كان دخلت بـ Google نحتفظو زادة بمعرّف Google.',
          'القراية متاعك: الدروس، الأجوبة، النتائج، الكلمات، الغلطات المتكررة، وقت القراية والشهايد.',
          'كلامك مع الذكاء الاصطناعي: الرسائل للأستاذ، النصوص اللي كتبتها مع التصحيح، وملاحظات قصيرة تعاون الأستاذ باش يتبّعك.',
          'الامتحانات البيضاء: الأجوبة، النصوص اللي كتبتها، نص الأجوبة الشفوية، التصحيح والنتائج.',
          'الخلاص: الطريقة، المبلغ، المرجع والـ capture اللي بعثتها.',
        ] },
        { title: 'الذكاء الاصطناعي', items: [
          'الأستاذ الذكي والتصحيح والصوت يخدمو بـ Google Gemini. النص والصوت اللازمين يتبعثو لـ Google باش يجاوب.',
          'قبل ما نبعثو النصوص، نخبّيو الإيميلات والـ IBAN والأرقام الطويلة. في المكالمة المباشرة صوتك يمشي طول لـ Google من غير التخبية هذي.',
          'حسب عرض Google المستعمل، Google تنجّم تستعمل المحتوى باش تحسّن خدماتها. ما تكتبش وما تقولش حاجة حساسة.',
          'DeutschPath ما يحتفظش بتسجيلات صوتك. نص المكالمات مع الأستاذ يتسجّل مع رسائلك.',
        ] },
        { title: 'شكون ينجّم يشوف معطياتك', items: [
          'الأساتذة والمسؤولين متاع DeutschPath يشوفو التقدّم متاعك. المسؤولين يشوفو زادة الخلاص.',
          'مزوّدي الخدمات التقنية (الاستضافة، الإيميل، Google) يعالجو المعطيات اللازمة لخدمتهم.',
          'أي واحد عندو كود الشهادة ينجّم يثبّت الاسم والمستوى والنتيجة والتاريخ.',
          'ما نبيعوش معطياتك وما نعرضوش إشهار.',
        ] },
        { title: 'قدّاش نحتفظو بيها', items: [
          'المحادثات مع الأستاذ والنصوص المصحّحة تتفسّخ وحدها بعد مدة طويلة من غير استعمال (180 يوم عادة).',
          'الباقي يقعد ما دام الحساب موجود.',
        ] },
        { title: 'الكوكيز والتخزين', items: [
          'كوكي الدخول يخلّيك داخل. المتصفح يتفكّر زادة المظهر، اللغة، الأرقام القياسية في الألعاب والمصادر المحفوظة.',
          'ما نستعملوش كوكيز إشهار ولا أدوات تتبّع. فيديوهات YouTube وVimeo وزر Google يتبعو قواعد الخدمات هذيكا.',
        ] },
        { title: 'حقوقك', items: [
          'في «البروفيل متاعي» تنجّم تصلّح معلوماتك، تنزّل معطياتك وتفسّخ حسابك.',
          'التفسيخ في التطبيق يصير في الحين ونهائي. نسخ احتياطية تقنية تنجّم تقعد مدة محدودة.',
        ] },
      ],
    },
  },
  terms: {
    fr: {
      title: 'Conditions d’utilisation',
      intro: 'En créant un compte, tu acceptes ces règles simples.',
      sections: [
        { title: 'Le service', items: [
          'DeutschPath propose des leçons d’allemand de A0 à B2, des exercices, des jeux et un professeur IA.',
          'L’IA peut se tromper. Vérifie les informations importantes, surtout pour un examen, un visa ou un contrat.',
        ] },
        { title: 'Ton compte', items: [
          'Donne une adresse e-mail valide, garde ton mot de passe pour toi et n’utilise qu’un compte personnel.',
          'Si tu es mineur, demande l’accord d’un parent ou tuteur avant de t’inscrire et de payer.',
        ] },
        { title: 'Essai et abonnement', items: [
          'Chaque nouveau compte commence par un essai gratuit. Sa durée et le prix de l’abonnement sont affichés avant l’inscription et sur la page Abonnement.',
          'Le paiement se fait par les moyens affichés sur cette page. L’accès est ouvert après vérification de ta preuve de paiement.',
          'Il n’y a pas de prélèvement automatique : tu renouvelles seulement si tu le veux.',
          'Pour une erreur de paiement ou une demande de remboursement, contacte-nous.',
        ] },
        { title: 'Certificats', items: [
          'Les certificats attestent ta réussite aux examens internes de DeutschPath. Ils ne remplacent pas un examen officiel (Goethe, ÖSD, telc, TestDaF).',
        ] },
        { title: 'Règles d’usage', items: [
          'Ne copie pas les contenus en masse, n’essaie pas de contourner les limites ou la sécurité, et n’envoie pas de contenu illégal ou blessant.',
          'Un compte qui ne respecte pas ces règles peut être suspendu.',
        ] },
        { title: 'Sites externes', items: [
          'La page Sources mène vers des sites indépendants. DeutschPath n’est pas responsable de leur contenu ni de leurs prix.',
        ] },
      ],
    },
    en: {
      title: 'Terms of use',
      intro: 'By creating an account you accept these simple rules.',
      sections: [
        { title: 'The service', items: [
          'DeutschPath offers German lessons from A0 to B2, exercises, games and an AI teacher.',
          'The AI can be wrong. Check important information, especially for an exam, a visa or a contract.',
        ] },
        { title: 'Your account', items: [
          'Give a valid email address, keep your password to yourself and use one personal account.',
          'If you are a minor, ask a parent or guardian before signing up and paying.',
        ] },
        { title: 'Trial and subscription', items: [
          'Every new account starts with a free trial. Its length and the subscription price are shown before you sign up and on the Subscription page.',
          'You pay with the methods shown on that page. Access opens once your proof of payment has been checked.',
          'There is no automatic charge: you renew only if you want to.',
          'For a payment mistake or a refund request, contact us.',
        ] },
        { title: 'Certificates', items: [
          'Certificates show that you passed DeutschPath’s own exams. They do not replace an official exam (Goethe, ÖSD, telc, TestDaF).',
        ] },
        { title: 'Fair use', items: [
          'Do not copy content in bulk, try to get around limits or security, or send illegal or hurtful content.',
          'An account that breaks these rules can be suspended.',
        ] },
        { title: 'External sites', items: [
          'The Sources page links to independent sites. DeutschPath is not responsible for their content or prices.',
        ] },
      ],
    },
    ar: {
      title: 'شروط الاستعمال',
      intro: 'كي تعمل حساب، تقبل القواعد الساهلة هذي.',
      sections: [
        { title: 'الخدمة', items: [
          'DeutschPath يقدّم دروس ألمانية من A0 لـ B2، تمارين، ألعاب وأستاذ ذكي.',
          'الذكاء الاصطناعي ينجّم يغلط. ثبّت في المعلومات المهمة، خاصة للامتحان ولا الفيزا ولا العقد.',
        ] },
        { title: 'الحساب متاعك', items: [
          'حط إيميل صحيح، خلّي كلمة السر عندك، واستعمل حساب شخصي واحد.',
          'كان عمرك أقل من 18، اطلب موافقة الوالدين ولا الولي قبل ما تسجّل وتخلّص.',
        ] },
        { title: 'التجربة والاشتراك', items: [
          'كل حساب جديد يبدا بتجربة بلاش. المدة وسوم الاشتراك مكتوبين قبل التسجيل وفي صفحة الاشتراك.',
          'الخلاص بالطرق المكتوبة في الصفحة هذيكا. النفاذ يتحل بعد ما نثبّتو في إثبات الخلاص.',
          'ما فمّاش اقتطاع أوتوماتيكي: تجدّد كان كي تحب.',
          'كان صارت غلطة في الخلاص ولا تحب ترجّع فلوسك، اتصل بينا.',
        ] },
        { title: 'الشهايد', items: [
          'الشهايد تثبت اللي نجحت في امتحانات DeutschPath الداخلية. ما تعوّضش امتحان رسمي (Goethe، ÖSD، telc، TestDaF).',
        ] },
        { title: 'قواعد الاستعمال', items: [
          'ما تنسخش المحتوى بالجملة، ما تحاولش تتخطّى الحدود ولا الحماية، وما تبعثش محتوى ممنوع ولا جارح.',
          'الحساب اللي ما يحترمش القواعد ينجّم يتوقّف.',
        ] },
        { title: 'المواقع الخارجية', items: [
          'صفحة المصادر تهزّك لمواقع مستقلة. DeutschPath موش مسؤول على محتواها ولا أسوامها.',
        ] },
      ],
    },
  },
};

-- =====================================================================================
-- DEVELOPMENT SAMPLE CONTENT — NOT TEACHER-APPROVED CURRICULUM.
--
-- Loaded only by the `dev` and `test` profiles (Flyway location db/seed-dev). Never runs in
-- production. Every row is flagged is_sample = true and every title says "(exemple)" so the UI
-- can label it. Purpose: exercise every feature end-to-end (progression, all exercise types,
-- assessments, vocabulary) until real lessons are authored by teachers in the admin area.
--
-- Repeatable migration: re-applied when this file changes. It first removes the previous sample
-- data (which also removes dev progress on sample lessons — acceptable for development only).
-- =====================================================================================

DELETE FROM vocabulary_items WHERE is_sample = TRUE;
DELETE FROM courses WHERE id = '10000000-0000-4000-8000-000000000001';

INSERT INTO courses (id, slug, title, description, status, is_sample) VALUES
('10000000-0000-4000-8000-000000000001', 'allemand-exemple',
 'Allemand de A0 à A1 (parcours d''exemple)',
 'Contenu de démonstration pour le développement. Il n''a pas été validé par un enseignant et sera remplacé par le programme officiel.',
 'PUBLISHED', TRUE);

INSERT INTO course_levels (id, course_id, cefr_code, title, description, position, status) VALUES
('20000000-0000-4000-8000-0000000000a0', '10000000-0000-4000-8000-000000000001', 'A0', 'Pré-A1 · Premiers pas',
 'Saluer, se présenter, compter.', 1, 'PUBLISHED'),
('20000000-0000-4000-8000-0000000000a1', '10000000-0000-4000-8000-000000000001', 'A1', 'A1 · Les bases',
 'Conjuguer au présent, reconnaître le genre des noms.', 2, 'PUBLISHED');

INSERT INTO modules (id, level_id, slug, title, description, position, status) VALUES
('30000000-0000-4000-8000-000000000001', '20000000-0000-4000-8000-0000000000a0', 'premiers-pas',
 'Premiers pas (exemple)', 'Les toutes premières phrases pour se débrouiller.', 1, 'PUBLISHED'),
('30000000-0000-4000-8000-000000000002', '20000000-0000-4000-8000-0000000000a1', 'mon-quotidien',
 'Mon quotidien (exemple)', 'Parler de soi au présent.', 1, 'PUBLISHED');

INSERT INTO lessons (id, module_id, slug, title, summary, explanation, estimated_minutes, position, status, completion_rule, is_sample) VALUES
('40000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001', 'saluer',
 'Saluer et prendre congé (exemple)',
 'Dire bonjour et au revoir selon le moment et la personne.',
 E'## Bonjour selon l''heure\n\n- **Guten Morgen** : le matin, jusqu''à environ 11 h.\n- **Guten Tag** : la journée.\n- **Guten Abend** : le soir, en arrivant.\n- **Gute Nacht** : seulement pour se quitter avant d''aller dormir.\n\n## Formel ou informel ?\n\n**Hallo** et **Tschüss** s''utilisent avec les amis et la famille. Avec un professeur ou à l''administration, dis plutôt **Guten Tag** et **Auf Wiedersehen**.',
 12, 1, 'PUBLISHED', 'ASSESSMENT_PASSED', TRUE),
('40000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000001', 'se-presenter',
 'Se présenter (exemple)',
 'Dire son nom, d''où l''on vient et demander le nom de quelqu''un.',
 E'## Dire son nom\n\n**Ich heiße …** ou **Ich bin …** : *Ich heiße Amira.*\n\n## Dire d''où l''on vient\n\n**Ich komme aus …** : *Ich komme aus Tunesien.*\n\n## Demander le nom\n\n- à un ami : **Wie heißt du?**\n- poliment : **Wie heißen Sie?** (Sie s''écrit toujours avec une majuscule)',
 15, 2, 'PUBLISHED', 'ASSESSMENT_PASSED', TRUE),
('40000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000001', 'nombres-0-20',
 'Les nombres de 0 à 20 (exemple)',
 'Compter, dire son âge et éviter les pièges de 16 et 17.',
 E'## De 0 à 12\n\nnull, eins, zwei, drei, vier, fünf, sechs, sieben, acht, neun, zehn, elf, zwölf\n\n## De 13 à 19 : unité + zehn\n\ndreizehn, vierzehn, fünfzehn, **sechzehn** (sans s), **siebzehn** (sans en), achtzehn, neunzehn\n\n## 20\n\n**zwanzig**',
 15, 3, 'PUBLISHED', 'ASSESSMENT_PASSED', TRUE),
('40000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', 'present-verbes-reguliers',
 'Le présent des verbes réguliers (exemple)',
 'Conjuguer lernen, wohnen, kommen et placer le verbe en deuxième position.',
 E'## Les terminaisons\n\n| Personne | Terminaison | lernen |\n|---|---|---|\n| ich | -e | lerne |\n| du | -st | lernst |\n| er/sie/es | -t | lernt |\n| wir | -en | lernen |\n| ihr | -t | lernt |\n| sie/Sie | -en | lernen |\n\n## Le verbe en position 2\n\nDans une phrase déclarative, le verbe conjugué est **toujours le deuxième élément** : *Heute **lerne** ich Deutsch.*',
 20, 1, 'PUBLISHED', 'ASSESSMENT_PASSED', TRUE),
('40000000-0000-4000-8000-000000000005', '30000000-0000-4000-8000-000000000002', 'articles-der-die-das',
 'Les articles der, die, das (exemple)',
 'Reconnaître le genre des noms courants et utiliser l''article défini.',
 E'## Trois genres\n\n- **der** : masculin — *der Tisch*\n- **die** : féminin — *die Lampe*\n- **das** : neutre — *das Buch*\n\nLe genre allemand ne correspond pas toujours au français : *la table* → **der** Tisch.\n\n## Astuces\n\n- Les mots en **-chen** sont neutres : *das Mädchen*.\n- Au pluriel, l''article défini est toujours **die** : *die Bücher*.\n\nApprends toujours un nom **avec** son article.',
 18, 2, 'PUBLISHED', 'ASSESSMENT_PASSED', TRUE);

INSERT INTO lesson_prerequisites (lesson_id, prerequisite_id) VALUES
('40000000-0000-4000-8000-000000000002', '40000000-0000-4000-8000-000000000001'),
('40000000-0000-4000-8000-000000000003', '40000000-0000-4000-8000-000000000002'),
('40000000-0000-4000-8000-000000000004', '40000000-0000-4000-8000-000000000003'),
('40000000-0000-4000-8000-000000000005', '40000000-0000-4000-8000-000000000004');

INSERT INTO lesson_objectives (id, lesson_id, code, description, skill, position) VALUES
('41000000-0000-4000-8000-000000000011', '40000000-0000-4000-8000-000000000001', 'SAMPLE.A0.M1.L1.O1', 'Saluer quelqu''un selon le moment de la journée.', 'VOCABULARY', 1),
('41000000-0000-4000-8000-000000000012', '40000000-0000-4000-8000-000000000001', 'SAMPLE.A0.M1.L1.O2', 'Choisir entre une formule formelle et informelle.', 'SPEAKING', 2),
('41000000-0000-4000-8000-000000000021', '40000000-0000-4000-8000-000000000002', 'SAMPLE.A0.M1.L2.O1', 'Dire son nom avec « Ich heiße … ».', 'GRAMMAR', 1),
('41000000-0000-4000-8000-000000000022', '40000000-0000-4000-8000-000000000002', 'SAMPLE.A0.M1.L2.O2', 'Dire d''où l''on vient avec « Ich komme aus … ».', 'SPEAKING', 2),
('41000000-0000-4000-8000-000000000023', '40000000-0000-4000-8000-000000000002', 'SAMPLE.A0.M1.L2.O3', 'Demander le nom de façon formelle ou informelle.', 'GRAMMAR', 3),
('41000000-0000-4000-8000-000000000031', '40000000-0000-4000-8000-000000000003', 'SAMPLE.A0.M1.L3.O1', 'Compter de 0 à 20.', 'VOCABULARY', 1),
('41000000-0000-4000-8000-000000000032', '40000000-0000-4000-8000-000000000003', 'SAMPLE.A0.M1.L3.O2', 'Écrire les nombres en lettres sans les pièges de 16 et 17.', 'WRITING', 2),
('41000000-0000-4000-8000-000000000041', '40000000-0000-4000-8000-000000000004', 'SAMPLE.A1.M1.L1.O1', 'Conjuguer un verbe régulier au présent.', 'GRAMMAR', 1),
('41000000-0000-4000-8000-000000000042', '40000000-0000-4000-8000-000000000004', 'SAMPLE.A1.M1.L1.O2', 'Placer le verbe conjugué en deuxième position.', 'GRAMMAR', 2),
('41000000-0000-4000-8000-000000000051', '40000000-0000-4000-8000-000000000005', 'SAMPLE.A1.M1.L2.O1', 'Reconnaître le genre des noms courants.', 'VOCABULARY', 1),
('41000000-0000-4000-8000-000000000052', '40000000-0000-4000-8000-000000000005', 'SAMPLE.A1.M1.L2.O2', 'Utiliser l''article défini au nominatif.', 'GRAMMAR', 2);

INSERT INTO lesson_examples (lesson_id, german, translation_fr, translation_ar, note, position) VALUES
('40000000-0000-4000-8000-000000000001', 'Guten Morgen!', 'Bonjour ! (le matin)', 'صباح الخير!', NULL, 1),
('40000000-0000-4000-8000-000000000001', 'Guten Tag, Frau Weber.', 'Bonjour, Madame Weber.', 'نهارك زين، مدام فيبر.', 'Formel', 2),
('40000000-0000-4000-8000-000000000001', 'Hallo, Sami!', 'Salut, Sami !', 'أهلا سامي!', 'Informel', 3),
('40000000-0000-4000-8000-000000000001', 'Tschüss, bis morgen!', 'Salut, à demain !', 'بالسلامة، نتلاقاو غدوة!', 'Informel', 4),
('40000000-0000-4000-8000-000000000001', 'Auf Wiedersehen!', 'Au revoir !', 'إلى اللقاء!', 'Formel', 5),
('40000000-0000-4000-8000-000000000002', 'Ich heiße Amira.', 'Je m''appelle Amira.', 'إسمي أميرة.', NULL, 1),
('40000000-0000-4000-8000-000000000002', 'Ich komme aus Tunesien.', 'Je viens de Tunisie.', 'أنا من تونس.', NULL, 2),
('40000000-0000-4000-8000-000000000002', 'Ich wohne in Sfax.', 'J''habite à Sfax.', 'نسكن في صفاقس.', NULL, 3),
('40000000-0000-4000-8000-000000000002', 'Wie heißt du?', 'Comment tu t''appelles ?', 'شنوّة اسمك؟', 'Informel', 4),
('40000000-0000-4000-8000-000000000002', 'Wie heißen Sie?', 'Comment vous appelez-vous ?', 'شنوّة اسمك؟ (بأدب)', 'Formel', 5),
('40000000-0000-4000-8000-000000000003', 'Ich bin neunzehn Jahre alt.', 'J''ai dix-neuf ans.', 'عمري تسعطاش سنة.', NULL, 1),
('40000000-0000-4000-8000-000000000003', 'sechzehn', 'seize', 'سطاش', 'Pas « sechszehn »', 2),
('40000000-0000-4000-8000-000000000003', 'siebzehn', 'dix-sept', 'سبعطاش', 'Pas « siebenzehn »', 3),
('40000000-0000-4000-8000-000000000004', 'Wir wohnen in Tunis.', 'Nous habitons à Tunis.', 'نسكنو في تونس.', NULL, 1),
('40000000-0000-4000-8000-000000000004', 'Du lernst Deutsch.', 'Tu apprends l''allemand.', 'إنتي تقرا ألماني.', NULL, 2),
('40000000-0000-4000-8000-000000000004', 'Heute lerne ich Deutsch.', 'Aujourd''hui, j''apprends l''allemand.', 'اليوم نقرا ألماني.', 'Verbe en position 2', 3),
('40000000-0000-4000-8000-000000000005', 'Der Tisch ist groß.', 'La table est grande.', 'الطاولة كبيرة.', 'Tisch est masculin', 1),
('40000000-0000-4000-8000-000000000005', 'Die Lampe ist neu.', 'La lampe est neuve.', 'اللمبة جديدة.', NULL, 2),
('40000000-0000-4000-8000-000000000005', 'Das Mädchen heißt Lina.', 'La fille s''appelle Lina.', 'الطفلة اسمها لينا.', 'Les mots en -chen sont neutres', 3),
('40000000-0000-4000-8000-000000000005', 'Die Bücher sind interessant.', 'Les livres sont intéressants.', 'الكتب مزيانة.', 'Pluriel : toujours die', 4);

INSERT INTO assessments (id, lesson_id, title, passing_score) VALUES
('50000000-0000-4000-8000-000000000001', '40000000-0000-4000-8000-000000000001', 'Contrôle : saluer', 75),
('50000000-0000-4000-8000-000000000002', '40000000-0000-4000-8000-000000000002', 'Contrôle : se présenter', 75),
('50000000-0000-4000-8000-000000000003', '40000000-0000-4000-8000-000000000003', 'Contrôle : les nombres', 75),
('50000000-0000-4000-8000-000000000004', '40000000-0000-4000-8000-000000000004', 'Contrôle : le présent', 75),
('50000000-0000-4000-8000-000000000005', '40000000-0000-4000-8000-000000000005', 'Contrôle : les articles', 75);

-- --------------------------------------------------------------------- exercises -----
-- id scheme 600000…LLNN : LL = lesson, NN < 50 practice, NN ≥ 50 assessment.
INSERT INTO exercises (id, lesson_id, assessment_id, type, prompt, instructions, config, explanation, objective_id, skill, error_tag, position) VALUES
-- Lesson 1 practice
('60000000-0000-4000-8000-000000000101', '40000000-0000-4000-8000-000000000001', NULL, 'MULTIPLE_CHOICE',
 'Il est 8 h du matin. Comment salues-tu ta voisine ?', 'Choisis une réponse.', '{}',
 'Le matin, on dit « Guten Morgen ». « Guten Abend » est pour le soir, « Gute Nacht » pour aller dormir.',
 '41000000-0000-4000-8000-000000000011', 'VOCABULARY', 'greeting_time_of_day', 1),
('60000000-0000-4000-8000-000000000102', '40000000-0000-4000-8000-000000000001', NULL, 'MATCHING',
 'Associe chaque salutation à sa traduction.', 'Relie les paires.', '{}',
 'Guten Morgen = bonjour (matin), Guten Abend = bonsoir, Gute Nacht = bonne nuit, Auf Wiedersehen = au revoir.',
 '41000000-0000-4000-8000-000000000011', 'VOCABULARY', NULL, 2),
-- Lesson 1 assessment
('60000000-0000-4000-8000-000000000151', NULL, '50000000-0000-4000-8000-000000000001', 'TRUE_FALSE',
 '« Gute Nacht » se dit pour saluer quelqu''un en arrivant le soir.', NULL, '{}',
 'Faux : « Gute Nacht » sert à se quitter avant d''aller dormir. En arrivant le soir, on dit « Guten Abend ».',
 '41000000-0000-4000-8000-000000000011', 'VOCABULARY', 'greeting_time_of_day', 1),
('60000000-0000-4000-8000-000000000152', NULL, '50000000-0000-4000-8000-000000000001', 'MULTIPLE_CHOICE',
 'Tu quittes ton professeur après le cours. Que dis-tu ?', NULL, '{}',
 '« Auf Wiedersehen » est la formule polie pour prendre congé.',
 '41000000-0000-4000-8000-000000000012', 'SPEAKING', 'formal_informal', 2),
('60000000-0000-4000-8000-000000000153', NULL, '50000000-0000-4000-8000-000000000001', 'FILL_BLANK',
 'Il est 14 h. Complète : « Guten ___, Frau Weber! »', 'Écris le mot manquant.',
 '{"blanks":[{"accepted":["Tag"]}],"caseSensitive":false}',
 'Pendant la journée, on dit « Guten Tag ». Les noms prennent une majuscule : Tag.',
 '41000000-0000-4000-8000-000000000011', 'VOCABULARY', 'greeting_time_of_day', 3),
('60000000-0000-4000-8000-000000000154', NULL, '50000000-0000-4000-8000-000000000001', 'MULTIPLE_CHOICE',
 'Quelle salutation est informelle ?', NULL, '{}',
 '« Hallo » s''utilise entre amis. « Guten Tag » et « Auf Wiedersehen » sont formels.',
 '41000000-0000-4000-8000-000000000012', 'SPEAKING', 'formal_informal', 4),
-- Lesson 2 practice
('60000000-0000-4000-8000-000000000201', '40000000-0000-4000-8000-000000000002', NULL, 'SENTENCE_ORDER',
 'Remets les mots dans l''ordre : « Je viens de Tunisie. »', 'Touche les mots dans le bon ordre.', '{}',
 'Ich komme aus Tunesien. Le verbe « komme » est en deuxième position.',
 '41000000-0000-4000-8000-000000000022', 'GRAMMAR', 'verb_position_v2', 1),
('60000000-0000-4000-8000-000000000202', '40000000-0000-4000-8000-000000000002', NULL, 'FILL_BLANK',
 'Complète : « Ich ___ Youssef. »', 'Écris le verbe.',
 '{"blanks":[{"accepted":["heiße","heisse","bin"]}],"caseSensitive":false}',
 '« Ich heiße Youssef » ou « Ich bin Youssef ».',
 '41000000-0000-4000-8000-000000000021', 'GRAMMAR', NULL, 2),
-- Lesson 2 assessment
('60000000-0000-4000-8000-000000000251', NULL, '50000000-0000-4000-8000-000000000002', 'MULTIPLE_CHOICE',
 'À l''administration, comment demandes-tu son nom à l''employé ?', NULL, '{}',
 'Avec une personne inconnue ou en contexte officiel, on vouvoie : « Wie heißen Sie? ».',
 '41000000-0000-4000-8000-000000000023', 'GRAMMAR', 'formal_informal', 1),
('60000000-0000-4000-8000-000000000252', NULL, '50000000-0000-4000-8000-000000000002', 'TRANSLATION',
 'Traduis en allemand : « Je viens de Tunisie. »', 'Écris la phrase complète.',
 '{"accepted":["Ich komme aus Tunesien."],"caseSensitive":false}',
 'Ich komme aus Tunesien.',
 '41000000-0000-4000-8000-000000000022', 'WRITING', NULL, 2),
('60000000-0000-4000-8000-000000000253', NULL, '50000000-0000-4000-8000-000000000002', 'SENTENCE_ORDER',
 'Remets dans l''ordre : « Comment tu t''appelles ? »', NULL, '{}',
 'Wie heißt du? Dans une question avec mot interrogatif, le verbe suit directement « Wie ».',
 '41000000-0000-4000-8000-000000000023', 'GRAMMAR', 'verb_position_v2', 3),
('60000000-0000-4000-8000-000000000254', NULL, '50000000-0000-4000-8000-000000000002', 'FILL_BLANK',
 'Complète : « Ich komme ___ Tunesien. »', NULL,
 '{"blanks":[{"accepted":["aus"]}],"caseSensitive":false}',
 'Pour l''origine, on utilise « aus » : Ich komme aus Tunesien.',
 '41000000-0000-4000-8000-000000000022', 'GRAMMAR', 'preposition_aus', 4),
-- Lesson 3 practice
('60000000-0000-4000-8000-000000000301', '40000000-0000-4000-8000-000000000003', NULL, 'MATCHING',
 'Associe chaque nombre à son chiffre.', NULL, '{}', 'drei = 3, sieben = 7, zwölf = 12, zwanzig = 20.',
 '41000000-0000-4000-8000-000000000031', 'VOCABULARY', NULL, 1),
('60000000-0000-4000-8000-000000000302', '40000000-0000-4000-8000-000000000003', NULL, 'MULTIPLE_CHOICE',
 'Comment écrit-on 17 en lettres ?', NULL, '{}', '17 = siebzehn (on enlève « en » de sieben).',
 '41000000-0000-4000-8000-000000000032', 'WRITING', 'number_spelling', 2),
-- Lesson 3 assessment
('60000000-0000-4000-8000-000000000351', NULL, '50000000-0000-4000-8000-000000000003', 'FILL_BLANK',
 '10 + 1 = ___ (écris le nombre en lettres)', NULL,
 '{"blanks":[{"accepted":["elf"]}],"caseSensitive":false}', '11 = elf.',
 '41000000-0000-4000-8000-000000000032', 'WRITING', 'number_spelling', 1),
('60000000-0000-4000-8000-000000000352', NULL, '50000000-0000-4000-8000-000000000003', 'MULTIPLE_CHOICE',
 'Quel nombre est « sechzehn » ?', NULL, '{}', 'sechzehn = 16.',
 '41000000-0000-4000-8000-000000000031', 'VOCABULARY', 'number_recognition', 2),
('60000000-0000-4000-8000-000000000353', NULL, '50000000-0000-4000-8000-000000000003', 'TRUE_FALSE',
 '« zwanzig » veut dire 20.', NULL, '{}', 'Vrai : zwanzig = 20.',
 '41000000-0000-4000-8000-000000000031', 'VOCABULARY', 'number_recognition', 3),
('60000000-0000-4000-8000-000000000354', NULL, '50000000-0000-4000-8000-000000000003', 'FILL_BLANK',
 'Complète avec 19 en lettres : « Ich bin ___ Jahre alt. »', NULL,
 '{"blanks":[{"accepted":["neunzehn"]}],"caseSensitive":false}', '19 = neunzehn.',
 '41000000-0000-4000-8000-000000000032', 'WRITING', 'number_spelling', 4),
-- Lesson 4 practice
('60000000-0000-4000-8000-000000000401', '40000000-0000-4000-8000-000000000004', NULL, 'FILL_BLANK',
 'Complète avec « lernen » : « Du ___ Deutsch. »', NULL,
 '{"blanks":[{"accepted":["lernst"]}],"caseSensitive":false}', 'Avec « du », la terminaison est -st : du lernst.',
 '41000000-0000-4000-8000-000000000041', 'GRAMMAR', 'verb_ending_du', 1),
('60000000-0000-4000-8000-000000000402', '40000000-0000-4000-8000-000000000004', NULL, 'MULTIPLE_CHOICE',
 'Complète : « Wir ___ in Sousse. »', NULL, '{}', 'Avec « wir », la terminaison est -en : wir wohnen.',
 '41000000-0000-4000-8000-000000000041', 'GRAMMAR', 'verb_ending_plural', 2),
-- Lesson 4 assessment
('60000000-0000-4000-8000-000000000451', NULL, '50000000-0000-4000-8000-000000000004', 'FILL_BLANK',
 'Complète avec « kommen » : « Er ___ aus Bizerte. »', NULL,
 '{"blanks":[{"accepted":["kommt"]}],"caseSensitive":false}', 'Avec « er », la terminaison est -t : er kommt.',
 '41000000-0000-4000-8000-000000000041', 'GRAMMAR', 'verb_ending_3sg', 1),
('60000000-0000-4000-8000-000000000452', NULL, '50000000-0000-4000-8000-000000000004', 'SENTENCE_ORDER',
 'Mets le verbe en 2e position : « Aujourd''hui, j''apprends l''allemand. »', NULL, '{}',
 'Heute lerne ich Deutsch. « Heute » occupe la 1re position, donc le verbe vient juste après, puis le sujet.',
 '41000000-0000-4000-8000-000000000042', 'GRAMMAR', 'verb_position_v2', 2),
('60000000-0000-4000-8000-000000000453', NULL, '50000000-0000-4000-8000-000000000004', 'MULTIPLE_CHOICE',
 'Complète : « Ihr ___ gut Deutsch. »', NULL, '{}', 'Avec « ihr », la terminaison est -t : ihr sprecht.',
 '41000000-0000-4000-8000-000000000041', 'GRAMMAR', 'verb_ending_plural', 3),
('60000000-0000-4000-8000-000000000454', NULL, '50000000-0000-4000-8000-000000000004', 'SHORT_ANSWER',
 'Écris une phrase en allemand pour dire où tu habites.', 'Réponse libre (une phrase).',
 '{"sampleAnswer":"Ich wohne in Tunis.","rubric":"Phrase complète au présent, verbe wohnen conjugué à la 1re personne, préposition in + ville."}',
 'Exemple : Ich wohne in Tunis.',
 '41000000-0000-4000-8000-000000000041', 'WRITING', NULL, 4),
-- Lesson 5 practice
('60000000-0000-4000-8000-000000000501', '40000000-0000-4000-8000-000000000005', NULL, 'MULTIPLE_CHOICE',
 'Complète : « ___ Buch ist neu. »', NULL, '{}', 'Buch est neutre : das Buch.',
 '41000000-0000-4000-8000-000000000051', 'VOCABULARY', 'article_gender', 1),
('60000000-0000-4000-8000-000000000502', '40000000-0000-4000-8000-000000000005', NULL, 'MATCHING',
 'Associe chaque nom à son article.', NULL, '{}', 'der Tisch, die Lampe, das Buch.',
 '41000000-0000-4000-8000-000000000051', 'VOCABULARY', 'article_gender', 2),
-- Lesson 5 assessment
('60000000-0000-4000-8000-000000000551', NULL, '50000000-0000-4000-8000-000000000005', 'MULTIPLE_CHOICE',
 'Complète : « ___ Mädchen heißt Lina. »', NULL, '{}', 'Les mots en -chen sont neutres : das Mädchen.',
 '41000000-0000-4000-8000-000000000051', 'VOCABULARY', 'article_gender', 1),
('60000000-0000-4000-8000-000000000552', NULL, '50000000-0000-4000-8000-000000000005', 'TRUE_FALSE',
 'Au pluriel (nominatif), l''article défini est toujours « die ».', NULL, '{}', 'Vrai : die Bücher, die Tische, die Lampen.',
 '41000000-0000-4000-8000-000000000052', 'GRAMMAR', 'article_plural', 2),
('60000000-0000-4000-8000-000000000553', NULL, '50000000-0000-4000-8000-000000000005', 'FILL_BLANK',
 'Complète avec l''article défini : « ___ Tisch ist groß. »', NULL,
 '{"blanks":[{"accepted":["der"]}],"caseSensitive":false}', 'Tisch est masculin : der Tisch.',
 '41000000-0000-4000-8000-000000000052', 'GRAMMAR', 'article_gender', 3),
('60000000-0000-4000-8000-000000000554', NULL, '50000000-0000-4000-8000-000000000005', 'MULTIPLE_CHOICE',
 'Quel est l''article de « Lampe » ?', NULL, '{}', 'Lampe est féminin : die Lampe.',
 '41000000-0000-4000-8000-000000000051', 'VOCABULARY', 'article_gender', 4);

-- ---------------------------------------------------------------- options -----------
INSERT INTO exercise_options (exercise_id, label, is_correct, position, side, match_key) VALUES
-- L1 P1
('60000000-0000-4000-8000-000000000101', 'Guten Morgen!', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000101', 'Guten Abend!', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000101', 'Gute Nacht!', FALSE, 3, NULL, NULL),
-- L1 P2 matching
('60000000-0000-4000-8000-000000000102', 'Guten Morgen', FALSE, 1, 'LEFT', 'a'),
('60000000-0000-4000-8000-000000000102', 'Guten Abend', FALSE, 2, 'LEFT', 'b'),
('60000000-0000-4000-8000-000000000102', 'Gute Nacht', FALSE, 3, 'LEFT', 'c'),
('60000000-0000-4000-8000-000000000102', 'Auf Wiedersehen', FALSE, 4, 'LEFT', 'd'),
('60000000-0000-4000-8000-000000000102', 'Bonjour (le matin)', FALSE, 1, 'RIGHT', 'a'),
('60000000-0000-4000-8000-000000000102', 'Bonsoir', FALSE, 2, 'RIGHT', 'b'),
('60000000-0000-4000-8000-000000000102', 'Bonne nuit', FALSE, 3, 'RIGHT', 'c'),
('60000000-0000-4000-8000-000000000102', 'Au revoir', FALSE, 4, 'RIGHT', 'd'),
-- L1 A1 true/false
('60000000-0000-4000-8000-000000000151', 'Vrai', FALSE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000151', 'Faux', TRUE, 2, NULL, NULL),
-- L1 A2
('60000000-0000-4000-8000-000000000152', 'Auf Wiedersehen!', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000152', 'Hallo!', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000152', 'Guten Morgen!', FALSE, 3, NULL, NULL),
-- L1 A4
('60000000-0000-4000-8000-000000000154', 'Hallo', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000154', 'Guten Tag', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000154', 'Auf Wiedersehen', FALSE, 3, NULL, NULL),
-- L2 P1 order
('60000000-0000-4000-8000-000000000201', 'Ich', FALSE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000201', 'komme', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000201', 'aus', FALSE, 3, NULL, NULL),
('60000000-0000-4000-8000-000000000201', 'Tunesien', FALSE, 4, NULL, NULL),
-- L2 A1
('60000000-0000-4000-8000-000000000251', 'Wie heißen Sie?', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000251', 'Wie heißt du?', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000251', 'Wie heiße ich?', FALSE, 3, NULL, NULL),
-- L2 A3 order
('60000000-0000-4000-8000-000000000253', 'Wie', FALSE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000253', 'heißt', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000253', 'du', FALSE, 3, NULL, NULL),
-- L3 P1 matching
('60000000-0000-4000-8000-000000000301', 'drei', FALSE, 1, 'LEFT', 'a'),
('60000000-0000-4000-8000-000000000301', 'sieben', FALSE, 2, 'LEFT', 'b'),
('60000000-0000-4000-8000-000000000301', 'zwölf', FALSE, 3, 'LEFT', 'c'),
('60000000-0000-4000-8000-000000000301', 'zwanzig', FALSE, 4, 'LEFT', 'd'),
('60000000-0000-4000-8000-000000000301', '3', FALSE, 1, 'RIGHT', 'a'),
('60000000-0000-4000-8000-000000000301', '7', FALSE, 2, 'RIGHT', 'b'),
('60000000-0000-4000-8000-000000000301', '12', FALSE, 3, 'RIGHT', 'c'),
('60000000-0000-4000-8000-000000000301', '20', FALSE, 4, 'RIGHT', 'd'),
-- L3 P2
('60000000-0000-4000-8000-000000000302', 'siebzehn', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000302', 'siebenzehn', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000302', 'siebzig', FALSE, 3, NULL, NULL),
-- L3 A2
('60000000-0000-4000-8000-000000000352', '16', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000352', '6', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000352', '60', FALSE, 3, NULL, NULL),
-- L3 A3
('60000000-0000-4000-8000-000000000353', 'Vrai', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000353', 'Faux', FALSE, 2, NULL, NULL),
-- L4 P2
('60000000-0000-4000-8000-000000000402', 'wohnen', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000402', 'wohnt', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000402', 'wohne', FALSE, 3, NULL, NULL),
-- L4 A2 order
('60000000-0000-4000-8000-000000000452', 'Heute', FALSE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000452', 'lerne', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000452', 'ich', FALSE, 3, NULL, NULL),
('60000000-0000-4000-8000-000000000452', 'Deutsch', FALSE, 4, NULL, NULL),
-- L4 A3
('60000000-0000-4000-8000-000000000453', 'sprecht', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000453', 'sprechen', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000453', 'spricht', FALSE, 3, NULL, NULL),
-- L5 P1
('60000000-0000-4000-8000-000000000501', 'Das', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000501', 'Der', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000501', 'Die', FALSE, 3, NULL, NULL),
-- L5 P2 matching
('60000000-0000-4000-8000-000000000502', 'Tisch', FALSE, 1, 'LEFT', 'a'),
('60000000-0000-4000-8000-000000000502', 'Lampe', FALSE, 2, 'LEFT', 'b'),
('60000000-0000-4000-8000-000000000502', 'Buch', FALSE, 3, 'LEFT', 'c'),
('60000000-0000-4000-8000-000000000502', 'der', FALSE, 1, 'RIGHT', 'a'),
('60000000-0000-4000-8000-000000000502', 'die', FALSE, 2, 'RIGHT', 'b'),
('60000000-0000-4000-8000-000000000502', 'das', FALSE, 3, 'RIGHT', 'c'),
-- L5 A1
('60000000-0000-4000-8000-000000000551', 'Das', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000551', 'Die', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000551', 'Der', FALSE, 3, NULL, NULL),
-- L5 A2
('60000000-0000-4000-8000-000000000552', 'Vrai', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000552', 'Faux', FALSE, 2, NULL, NULL),
-- L5 A4
('60000000-0000-4000-8000-000000000554', 'die', TRUE, 1, NULL, NULL),
('60000000-0000-4000-8000-000000000554', 'der', FALSE, 2, NULL, NULL),
('60000000-0000-4000-8000-000000000554', 'das', FALSE, 3, NULL, NULL);

-- ---------------------------------------------------------------- vocabulary --------
INSERT INTO vocabulary_items (lesson_id, german, article, plural, part_of_speech, translation_fr, translation_ar, example_de, example_translation, cefr_level, is_sample) VALUES
('40000000-0000-4000-8000-000000000001', 'Guten Morgen', NULL, NULL, 'PHRASE', 'Bonjour (le matin)', 'صباح الخير', 'Guten Morgen, Frau Weber!', 'Bonjour, Madame Weber !', 'A0', TRUE),
('40000000-0000-4000-8000-000000000001', 'Guten Abend', NULL, NULL, 'PHRASE', 'Bonsoir', 'مساء الخير', 'Guten Abend, Herr Ali!', 'Bonsoir, Monsieur Ali !', 'A0', TRUE),
('40000000-0000-4000-8000-000000000001', 'Tschüss', NULL, NULL, 'PHRASE', 'Salut (pour partir)', 'بالسلامة', 'Tschüss, bis morgen!', 'Salut, à demain !', 'A0', TRUE),
('40000000-0000-4000-8000-000000000001', 'Auf Wiedersehen', NULL, NULL, 'PHRASE', 'Au revoir', 'إلى اللقاء', 'Auf Wiedersehen, Frau Weber!', 'Au revoir, Madame Weber !', 'A0', TRUE),
('40000000-0000-4000-8000-000000000002', 'heißen', NULL, NULL, 'VERB', 's''appeler', 'يتسمّى', 'Ich heiße Amira.', 'Je m''appelle Amira.', 'A0', TRUE),
('40000000-0000-4000-8000-000000000002', 'kommen', NULL, NULL, 'VERB', 'venir', 'يجي', 'Ich komme aus Tunesien.', 'Je viens de Tunisie.', 'A0', TRUE),
('40000000-0000-4000-8000-000000000002', 'wohnen', NULL, NULL, 'VERB', 'habiter', 'يسكن', 'Ich wohne in Sfax.', 'J''habite à Sfax.', 'A0', TRUE),
('40000000-0000-4000-8000-000000000003', 'zwölf', NULL, NULL, 'NUMBER', 'douze', 'ثناش', NULL, NULL, 'A0', TRUE),
('40000000-0000-4000-8000-000000000003', 'sechzehn', NULL, NULL, 'NUMBER', 'seize', 'سطاش', NULL, NULL, 'A0', TRUE),
('40000000-0000-4000-8000-000000000003', 'siebzehn', NULL, NULL, 'NUMBER', 'dix-sept', 'سبعطاش', NULL, NULL, 'A0', TRUE),
('40000000-0000-4000-8000-000000000003', 'zwanzig', NULL, NULL, 'NUMBER', 'vingt', 'عشرين', NULL, NULL, 'A0', TRUE),
('40000000-0000-4000-8000-000000000004', 'lernen', NULL, NULL, 'VERB', 'apprendre', 'يتعلّم', 'Wir lernen Deutsch.', 'Nous apprenons l''allemand.', 'A1', TRUE),
('40000000-0000-4000-8000-000000000004', 'sprechen', NULL, NULL, 'VERB', 'parler', 'يحكي', 'Ihr sprecht gut Deutsch.', 'Vous parlez bien allemand.', 'A1', TRUE),
('40000000-0000-4000-8000-000000000004', 'heute', NULL, NULL, 'ADVERB', 'aujourd''hui', 'اليوم', 'Heute lerne ich Deutsch.', 'Aujourd''hui, j''apprends l''allemand.', 'A1', TRUE),
('40000000-0000-4000-8000-000000000005', 'Tisch', 'der', 'Tische', 'NOUN', 'table', 'طاولة', 'Der Tisch ist groß.', 'La table est grande.', 'A1', TRUE),
('40000000-0000-4000-8000-000000000005', 'Lampe', 'die', 'Lampen', 'NOUN', 'lampe', 'لمبة', 'Die Lampe ist neu.', 'La lampe est neuve.', 'A1', TRUE),
('40000000-0000-4000-8000-000000000005', 'Buch', 'das', 'Bücher', 'NOUN', 'livre', 'كتاب', 'Das Buch ist interessant.', 'Le livre est intéressant.', 'A1', TRUE),
('40000000-0000-4000-8000-000000000005', 'Mädchen', 'das', 'Mädchen', 'NOUN', 'fille', 'طفلة', 'Das Mädchen heißt Lina.', 'La fille s''appelle Lina.', 'A1', TRUE);

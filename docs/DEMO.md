# DeutschPath — Script de démonstration (soutenance, 15 min)

Objectif : montrer en direct une **application web complète** et ses **deux modules IA**, puis
**comment l'IA a servi à construire le logiciel**. Chaque étape indique quoi dire et quoi montrer.

---

## Préparation (la veille et 10 min avant)

| Quoi | Comment |
|---|---|
| Application en ligne | URL Render (`docs/DEPLOYMENT.md`). **L'ouvrir 5 min avant** : l'offre gratuite se met en veille et met environ 1 min à redémarrer. |
| Plan B hors ligne | `docker compose --profile app up -d` → `http://localhost:8080` (vérifier la veille que les 3 conteneurs sont *healthy*). |
| Clé Gemini | Admin → `/admin/ai` → **Test connection** doit afficher OK. |
| Compte admin | `BOOTSTRAP_ADMIN_EMAIL` / `BOOTSTRAP_ADMIN_PASSWORD`. |
| Compte élève de démo | Créé **la veille** par une vraie inscription (aucune fausse progression en base) : faire l'onboarding (objectif Ausbildung, darija), terminer 2–3 leçons A0, réviser quelques mots, écrire un message au tuteur. Le tableau de bord montre alors de vraies données. |
| Second élève | Une adresse e-mail neuve pour montrer l'inscription en direct (étape 1). |
| Navigateur | Chrome ou Edge (micro autorisé pour le site), zoom 110 %, onglets prêts : app, `/admin/ai`, GitHub (Actions), `docs/RAPPORT.md`. |
| Micro | Casque conseillé : le coach de prononciation rejette à juste titre un audio bruité. |

---

## Déroulé

### 0. Le problème et la solution (1 min)

« Les apprenants tunisiens d'allemand ont des vidéos et des chatbots, mais pas d'école guidée qui
corrige et explique dans leur langue. DeutschPath est une application web Angular + Spring Boot +
PostgreSQL, de A0 à B2, avec deux modules IA : un **professeur conversationnel** et un module
d'**évaluation et de génération**. »

Montrer la page d'accueil et changer de langue : fr → darija (passage en RTL) → en.

### 1. Parcours élève (2 min)

1. **Inscription** avec l'adresse neuve → onboarding (objectif, niveau, darija). Mentionner : JWT
   en mémoire, refresh token `HttpOnly`, essai de 7 jours.
2. Se reconnecter avec l'**élève de démo** → **tableau de bord** : vraie progression venue de
   PostgreSQL, « prochaine activité », compétences.
3. Ouvrir une **leçon** → objectifs, vidéo, exercices corrigés par le serveur (les corrigés ne sont
   jamais envoyés au navigateur). Une leçon suivante est **verrouillée**.

### 2. Module 1 — Professeur IA (4 min)

1. `/app/tutor` → nouvelle conversation depuis la leçon en cours.
   Question : « شنوّة الفرق بين der, die, das ? » → la réponse arrive **en streaming**, en darija,
   avec l'allemand surligné de gauche à droite (`⟦…⟧`), adaptée au niveau A0/A1.
2. Écrire une phrase fausse : « Ich habe gestern nach Tunis gefahren. » → le tuteur dit qu'elle est
   fausse, donne la correction (bin … gefahren), explique pourquoi, puis propose un mini-exercice.
3. **Démonstration de confidentialité** : écrire « Mon numéro est +216 98 123 456, mail
   test@mail.tn, comment le dire en allemand ? ».
   → Expliquer que le modèle reçoit `[number]` et `[email]` : `PiiRedactor` à la frontière du
   fournisseur. Montrer `TutorPrivacyBoundaryTest` dans l'IDE ou sur GitHub.
4. **Mode vocal** : parler en darija → réponse lue phrase par phrase, l'allemand avec une voix
   allemande. Si le temps le permet : **appel temps réel** (Gemini Live). Expliquer le jeton
   éphémère : la clé API ne quitte jamais le serveur.

### 3. Module 2 — Évaluation et génération (3 min)

1. `/app/practice/writing` → coller :
   *« Liebe Frau Weber, ich habe ein Problem mit die Heizung. Sie funktioniert nicht seit drei Tage. Können Sie kommen morgen? »*
   → erreurs catégorisées (die → der Heizung, Tage → Tagen, ordre des mots), texte corrigé, version
   modèle. Insister : **le score /100 est calculé par le serveur** à partir d'un barème fixe ; une
   correction inventée (absente du texte) est supprimée.
2. `/app/practice/speaking` → lire la phrase proposée → transcription, problèmes de prononciation
   (ü, ch), aisance. Un enregistrement silencieux reçoit « NO_SPEECH » et **aucune note**.
3. `/app/practice/drill` → série générée au niveau de l'élève (ou réutilisée : coût partagé),
   soumission, correction déterministe. Montrer le bouton « signaler ».

### 4. Robustesse et coûts (1 min)

- Se connecter en **admin** → `/admin/ai` : requêtes, tokens et coût estimé par fonctionnalité, test
  de la clé.
- Expliquer les erreurs : sans clé → `503 AI_UNAVAILABLE` (le reste de l'application fonctionne) ;
  quota → `429` et quota rendu si l'appel échoue ; timeout et 5xx → 2 nouveaux essais, puis modèle
  de repli ; JSON invalide → 1 nouvel essai puis `502`.

### 5. L'IA dans le cycle de développement (3 min)

Ouvrir `docs/RAPPORT.md` §7 :

1. **Prompts réels** envoyés à Claude Code : concevoir avant de coder (P1), phases testables avec
   critères négatifs (« no fake data », « never claim a test passed… ») (P2–P3), exigences d'IA
   responsable (P4).
2. **Historique Git par phases** (Phase 1 → 2I → rattrapage) : l'IA a avancé phase par phase, avec
   des tests à chaque étape.
3. **GitHub Actions** : le pipeline CI vert (backend avec Testcontainers, frontend, images Docker).
4. Un exemple concret où **l'IA a trouvé un bug** visible seulement avec une vraie clé (bean ambigu,
   erreur Gemini « too many states ») et le test de non-régression ajouté.

### 6. Conclusion (30 s)

Rappeler les livrables : code versionné, démo déployée, prompts documentés, rapport, tests et CI.
Puis les limites : contenu à faire relire par un professeur, prononciation estimée, offre gratuite
de Gemini.

---

## Questions probables

| Question | Réponse courte |
|---|---|
| Pourquoi Gemini ? | Offre gratuite pour développer, audio natif (prononciation, Live), sorties contraintes par JSON Schema, bonne darija. Les ports `LlmClient` / `StructuredAi` permettent de changer de fournisseur (adaptateur Claude déjà présent). |
| Comment éviter les hallucinations ? | Le modèle ne fixe jamais la note finale ; les corrections sont vérifiées contre le texte ; la notation se fait uniquement contre le barème de l'enseignant ; confiance faible → pas de verdict ; le prompt interdit d'inventer du contenu de cours. |
| Et l'injection de prompt ? | Instructions fixes séparées des données, textes délimités `<<< >>>`, sortie contrainte par schéma puis revalidée ; un élève peut au pire dégrader sa propre réponse, jamais lire les données d'un autre (contexte construit côté serveur pour un seul élève). |
| Quelles données partent chez Google ? | Prénom, niveau, leçon, erreurs, texte de l'élève **masqué** (e-mail, téléphone, IBAN), audio pour la prononciation ; `store:false` ; rien n'est journalisé ; rétention de 180 jours. |
| Combien ça coûte ? | Tableau `/admin/ai` ; quotas par élève, budget mensuel, cache, séries partagées, modèle léger pour la notation : pensé pour un abonnement de 49 TND/mois. |
| Qu'a fait l'IA, qu'avez-vous fait ? | L'IA a généré le code, les tests et la documentation sur la base de mes prompts. Moi : la vision, les contraintes, l'approbation de chaque phase, les essais réels, le retour utilisateur transformé en exigences, et la vérification par les tests et la CI. |

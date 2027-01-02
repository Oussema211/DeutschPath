import { Routes } from '@angular/router';
import {
  authGuard,
  guestGuard,
  notOnboardedGuard,
  onboardedGuard,
  roleGuard,
} from './core/auth/guards';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    title: 'DeutschPath — Apprends l’allemand de A0 à B2',
    loadComponent: () => import('./features/landing/landing').then((m) => m.Landing),
  },
  {
    path: 'login',
    title: 'Connexion · DeutschPath',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/login').then((m) => m.Login),
  },
  {
    path: 'register',
    title: 'Créer un compte · DeutschPath',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/register').then((m) => m.Register),
  },
  {
    path: 'login/code',
    title: 'Code de connexion · DeutschPath',
    canActivate: [guestGuard],
    data: { loginRoute: true },
    loadComponent: () => import('./features/auth/email-code').then((m) => m.EmailCode),
  },
  {
    path: 'forgot-password',
    title: 'Mot de passe oublié · DeutschPath',
    loadComponent: () =>
      import('./features/auth/forgot-password').then((m) => m.ForgotPassword),
  },
  {
    // Reached from the emailed link; works signed in or not.
    path: 'reset-password',
    title: 'Nouveau mot de passe · DeutschPath',
    loadComponent: () => import('./features/auth/reset-password').then((m) => m.ResetPassword),
  },
  {
    // Email confirmation link / code, and passwordless sign-in links (?mode=login).
    path: 'confirm-email',
    title: 'Confirmer l’e-mail · DeutschPath',
    loadComponent: () => import('./features/auth/email-code').then((m) => m.EmailCode),
  },
  {
    path: 'welcome',
    title: 'Bienvenue · DeutschPath',
    canActivate: [authGuard, notOnboardedGuard],
    loadComponent: () => import('./features/onboarding/onboarding').then((m) => m.Onboarding),
  },
  {
    path: 'app',
    canActivate: [authGuard, onboardedGuard],
    loadComponent: () => import('./features/student/student-shell').then((m) => m.StudentShell),
    children: [
      {
        path: '',
        pathMatch: 'full',
        title: 'Aujourd’hui · DeutschPath',
        loadComponent: () => import('./features/student/dashboard').then((m) => m.DashboardPage),
      },
      {
        path: 'path',
        title: 'Parcours · DeutschPath',
        loadComponent: () => import('./features/student/path').then((m) => m.PathPage),
      },
      {
        path: 'modules/:id',
        title: 'Module · DeutschPath',
        loadComponent: () => import('./features/student/module').then((m) => m.ModulePage),
      },
      {
        path: 'lessons/:id',
        title: 'Leçon · DeutschPath',
        loadComponent: () =>
          import('./features/student/lesson/lesson-page').then((m) => m.LessonPage),
      },
      {
        path: 'revision',
        title: 'Révision · DeutschPath',
        loadComponent: () => import('./features/student/revision').then((m) => m.RevisionPage),
      },
      {
        path: 'revision/questions',
        title: 'Questions mélangées · DeutschPath',
        loadComponent: () => import('./features/student/mixed-review').then((m) => m.MixedReview),
      },
      {
        path: 'progress',
        title: 'Progrès · DeutschPath',
        loadComponent: () => import('./features/student/progress').then((m) => m.ProgressPage),
      },
      {
        path: 'practice',
        title: 'Pratique · DeutschPath',
        loadComponent: () => import('./features/practice/practice-hub').then((m) => m.PracticeHub),
      },
      {
        path: 'practice/writing',
        title: 'Coach d’écriture · DeutschPath',
        loadComponent: () => import('./features/practice/writing').then((m) => m.WritingPage),
      },
      {
        path: 'practice/speaking',
        title: 'Coach d’oral · DeutschPath',
        loadComponent: () => import('./features/practice/speaking').then((m) => m.SpeakingPage),
      },
      {
        path: 'practice/drill',
        title: 'Exercices · DeutschPath',
        loadComponent: () => import('./features/practice/drill').then((m) => m.DrillPage),
      },
      {
        path: 'exams',
        title: 'Examens blancs · DeutschPath',
        loadComponent: () => import('./features/exam/exams').then((m) => m.ExamsPage),
      },
      {
        path: 'exams/:id',
        title: 'Examen blanc · DeutschPath',
        loadComponent: () => import('./features/exam/sitting').then((m) => m.SittingPage),
      },
      {
        path: 'library',
        title: 'Sources · DeutschPath',
        loadComponent: () => import('./features/library/library').then((m) => m.LibraryPage),
      },
      {
        path: 'games',
        title: 'Jeux · DeutschPath',
        loadComponent: () => import('./features/games/games-hub').then((m) => m.GamesHub),
      },
      {
        path: 'games/articles',
        title: 'Der, die, das ? · DeutschPath',
        loadComponent: () => import('./features/games/articles').then((m) => m.ArticlesGame),
      },
      {
        path: 'games/memory',
        title: 'Memory · DeutschPath',
        loadComponent: () => import('./features/games/memory').then((m) => m.MemoryGame),
      },
      {
        path: 'games/listen',
        title: 'Hör zu ! · DeutschPath',
        loadComponent: () => import('./features/games/listen').then((m) => m.ListenGame),
      },
      {
        path: 'games/blitz',
        title: 'Blitz · DeutschPath',
        loadComponent: () => import('./features/games/blitz').then((m) => m.BlitzGame),
      },
      {
        path: 'games/scramble',
        title: 'Buchstabensalat · DeutschPath',
        loadComponent: () => import('./features/games/scramble').then((m) => m.ScrambleGame),
      },
      {
        path: 'placement',
        title: 'Test de niveau · DeutschPath',
        loadComponent: () => import('./features/practice/placement').then((m) => m.PlacementPage),
      },
      {
        path: 'tutor',
        title: 'Professeur IA · DeutschPath',
        loadComponent: () => import('./features/student/tutor').then((m) => m.TutorPage),
      },
      {
        path: 'subscription',
        title: 'Abonnement · DeutschPath',
        loadComponent: () => import('./features/student/subscription').then((m) => m.SubscriptionPage),
      },
      {
        path: 'certificates',
        title: 'Certificats · DeutschPath',
        loadComponent: () => import('./features/student/certificates').then((m) => m.CertificatesPage),
      },
      {
        path: 'certificates/:id',
        title: 'Certificat · DeutschPath',
        loadComponent: () => import('./features/student/certificates').then((m) => m.CertificateViewPage),
      },
      {
        path: 'profile',
        title: 'Profil · DeutschPath',
        loadComponent: () => import('./features/student/profile').then((m) => m.ProfilePage),
      },
    ],
  },
  {
    path: 'admin',
    canActivate: [authGuard, roleGuard('ADMIN', 'TEACHER')],
    loadComponent: () => import('./features/admin/admin-shell').then((m) => m.AdminShell),
    children: [
      {
        path: '',
        pathMatch: 'full',
        title: 'Élèves · Espace enseignant',
        loadComponent: () => import('./features/admin/admin-students').then((m) => m.AdminStudents),
      },
      {
        path: 'students/:id',
        title: 'Élève · Espace enseignant',
        loadComponent: () =>
          import('./features/admin/admin-students').then((m) => m.AdminStudentDetail),
      },
      {
        path: 'curriculum',
        title: 'Programme · Espace enseignant',
        loadComponent: () =>
          import('./features/admin/admin-curriculum').then((m) => m.AdminCurriculum),
      },
      {
        path: 'lessons/:id',
        title: 'Leçon · Espace enseignant',
        loadComponent: () => import('./features/admin/admin-lesson').then((m) => m.AdminLesson),
      },
      {
        path: 'payments',
        title: 'Paiements · Espace enseignant',
        loadComponent: () => import('./features/admin/admin-payments').then((m) => m.AdminPayments),
      },
      {
        path: 'ai',
        title: 'IA et coûts · Espace enseignant',
        loadComponent: () => import('./features/admin/admin-ai').then((m) => m.AdminAi),
      },
    ],
  },
  {
    // Public certificate check (employers, schools): no account needed.
    path: 'verify',
    title: 'Vérifier un certificat · DeutschPath',
    loadComponent: () => import('./features/verify/verify').then((m) => m.VerifyPage),
  },
  {
    path: 'verify/:code',
    title: 'Vérifier un certificat · DeutschPath',
    loadComponent: () => import('./features/verify/verify').then((m) => m.VerifyPage),
  },
  {
    path: 'privacy',
    title: 'Confidentialité · DeutschPath',
    data: { doc: 'privacy' },
    loadComponent: () => import('./features/legal/legal').then((m) => m.LegalPage),
  },
  {
    path: 'terms',
    title: 'Conditions d’utilisation · DeutschPath',
    data: { doc: 'terms' },
    loadComponent: () => import('./features/legal/legal').then((m) => m.LegalPage),
  },
  {
    // Internal design-system reference (not linked from the product).
    path: 'design',
    loadChildren: () =>
      import('./features/design-gallery/design-gallery.routes').then(
        (m) => m.DESIGN_GALLERY_ROUTES,
      ),
  },
  {
    path: '**',
    title: 'Page introuvable · DeutschPath',
    loadComponent: () => import('./features/not-found/not-found').then((m) => m.NotFound),
  },
];

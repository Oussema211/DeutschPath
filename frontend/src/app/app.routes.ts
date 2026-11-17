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
        path: 'progress',
        title: 'Progrès · DeutschPath',
        loadComponent: () => import('./features/student/progress').then((m) => m.ProgressPage),
      },
      {
        path: 'tutor',
        title: 'Professeur IA · DeutschPath',
        loadComponent: () => import('./features/student/tutor').then((m) => m.TutorPage),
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
    ],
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

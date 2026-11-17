import { Routes } from '@angular/router';

export const routes: Routes = [
  // Phase 1: the landing page arrives in Phase 2; until then the root opens the design system.
  { path: '', pathMatch: 'full', redirectTo: 'design' },
  {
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

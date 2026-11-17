import { Routes } from '@angular/router';
import { GalleryLayout } from './gallery-layout';

/**
 * Internal design-system reference (not part of the student product).
 * Every specimen on these pages uses clearly labelled sample data.
 */
export const DESIGN_GALLERY_ROUTES: Routes = [
  {
    path: '',
    component: GalleryLayout,
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'foundations' },
      {
        path: 'foundations',
        title: 'Fondations · Design system',
        loadComponent: () => import('./foundations-page').then((m) => m.FoundationsPage),
      },
      {
        path: 'components',
        title: 'Composants · Design system',
        loadComponent: () => import('./components-page').then((m) => m.ComponentsPage),
      },
      {
        path: 'patterns',
        title: 'Modèles · Design system',
        loadComponent: () => import('./patterns-page').then((m) => m.PatternsPage),
      },
    ],
  },
];

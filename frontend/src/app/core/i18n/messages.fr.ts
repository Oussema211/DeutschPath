/**
 * Source dictionary (French = default UI language).
 * Other locales must provide exactly the same keys (enforced by the `Messages` type).
 */
export const fr = {
  'app.name': 'DeutschPath',
  'app.tagline': 'Ton école d’allemand, de A0 à B2.',

  'common.loading': 'Chargement…',
  'common.close': 'Fermer',
  'common.retry': 'Réessayer',
  'common.continue': 'Continuer',
  'common.back': 'Retour',
  'common.minutes': '{n} min',
  'common.skipToContent': 'Aller au contenu',
  'common.optional': 'facultatif',
  'common.notifications': 'Notifications',

  'nav.main': 'Navigation principale',
  'nav.today': 'Aujourd’hui',
  'nav.path': 'Parcours',
  'nav.practice': 'Pratique',
  'nav.progress': 'Progrès',
  'nav.tutor': 'Prof IA',
  'nav.openMenu': 'Ouvrir le menu',

  'theme.label': 'Thème',
  'theme.system': 'Système',
  'theme.light': 'Clair',
  'theme.dark': 'Sombre',
  'theme.toggle': 'Changer de thème',

  'locale.label': 'Langue de l’interface',

  'lesson.state.locked': 'Verrouillée',
  'lesson.state.available': 'Disponible',
  'lesson.state.in_progress': 'En cours',
  'lesson.state.completed': 'Terminée',
  'lesson.state.mastered': 'Maîtrisée',

  'level.label': 'Niveau {level}',

  'progress.label': 'Progression',
  'progress.percent': '{n} %',

  'stepper.step': 'Étape {current} sur {total}',

  'gallery.foundations': 'Fondations',
  'gallery.components': 'Composants',
  'gallery.patterns': 'Modèles',

  'notFound.title': 'Cette page n’existe pas',
  'notFound.body': 'Le lien est peut-être ancien ou mal saisi.',
  'notFound.cta': 'Revenir à l’accueil',
} as const;

export type MessageKey = keyof typeof fr;
export type Messages = Record<MessageKey, string>;

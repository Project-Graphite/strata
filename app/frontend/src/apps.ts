import type { IconName } from './ui';

export interface Section {
  href: string;
  label: string;
  budgets?: boolean;
  tab?: false;
}

export interface AppEntry {
  key: string;
  label: string;
  description: string;
  icon: IconName;
  href: string;
  within?: string[];
  sections?: Section[];
  keep?: string;
}

export const appCatalogue: AppEntry[] = [
  {
    key: 'tasks',
    label: 'Tasks',
    description: 'Lists of things to do, with due dates, repeats and a board view, on your own or shared in a space.',
    icon: 'check-mark',
    href: '/tasks',
  },
  {
    key: 'agenda',
    label: 'Agenda',
    description: 'Your day, week and month in one place, with events, connected calendars and what is due.',
    icon: 'calendar',
    href: '/agenda',
    within: ['/events'],
    keep: 'date',
    sections: [
      { href: '/agenda/day', label: 'Day' },
      { href: '/agenda/week', label: 'Week' },
      { href: '/agenda/month', label: 'Month' },
      { href: '/agenda/list', label: 'List' },
      { href: '/agenda/calendars', label: 'Calendars', tab: false },
    ],
  },
  {
    key: 'pages',
    label: 'Pages',
    description: 'Notes and documents you can nest, link and share, plus quick notes for anything in passing.',
    icon: 'file',
    href: '/pages',
    within: ['/notes'],
    sections: [
      { href: '/pages', label: 'Pages' },
      { href: '/pages/quick-notes', label: 'Quick notes' },
      { href: '/pages/drafts', label: 'Drafts' },
    ],
  },
  {
    key: 'boards',
    label: 'Boards',
    description: 'Canvases for sketching ideas, arranging cards and laying out plans.',
    icon: 'board',
    href: '/boards',
    sections: [
      { href: '/boards', label: 'Boards' },
      { href: '/boards/drafts', label: 'Drafts' },
    ],
  },
  {
    key: 'bookmarks',
    label: 'Bookmarks',
    description: 'Links you save from anywhere, with a preview, tags and a place to read later.',
    icon: 'bookmark',
    href: '/bookmarks',
  },
  {
    key: 'journal',
    label: 'Journal',
    description: 'A daily entry and a weekly review of what you did and what comes next.',
    icon: 'pencil',
    href: '/journal',
  },
  {
    key: 'files',
    label: 'Files',
    description: 'Your own uploads in one library, with everything you attached in spaces beside them.',
    icon: 'library',
    href: '/files',
    sections: [
      { href: '/files', label: 'Files' },
      { href: '/files/storage', label: 'Storage' },
    ],
  },
  {
    key: 'spending',
    label: 'Spending',
    description: 'Accounts, transactions, budgets, recurring payments and your net worth over time.',
    icon: 'wallet',
    href: '/spending',
    keep: 'month',
    sections: [
      { href: '/spending', label: 'Overview' },
      { href: '/spending/transactions', label: 'Transactions' },
      { href: '/spending/accounts', label: 'Accounts' },
      { href: '/spending/budgets', label: 'Budgets', budgets: true },
      { href: '/spending/recurring', label: 'Recurring' },
      { href: '/spending/insights', label: 'Insights' },
      { href: '/spending/net-worth', label: 'Net worth' },
    ],
  },
  {
    key: 'goals',
    label: 'Goals',
    description: 'Goals for the year, quarter or month, with progress from a number or from linked tasks and habits.',
    icon: 'target',
    href: '/goals',
  },
  {
    key: 'people',
    label: 'People',
    description: 'Birthdays on your agenda with a reminder the day before, gift ideas, and the events you shared.',
    icon: 'users',
    href: '/people',
  },
  {
    key: 'recipes',
    label: 'Recipes and meals',
    description: 'Recipes you can paste from a link, a weekly meal plan, and a shopping list made from it.',
    icon: 'utensils',
    href: '/recipes',
    sections: [
      { href: '/recipes', label: 'Recipes' },
      { href: '/recipes/plan', label: 'Meal plan' },
    ],
  },
  {
    key: 'tidy',
    label: 'Tidy',
    description: 'Suggestions and rules that file, tag and clear out uploads in your spaces and clutter of your own, with an optional weekly summary.',
    icon: 'sparkles',
    href: '/tidy',
    sections: [
      { href: '/tidy', label: 'In spaces' },
      { href: '/tidy/yours', label: 'Yours' },
      { href: '/tidy/folder', label: 'This computer' },
      { href: '/tidy/history', label: 'History' },
    ],
  },
];

export function orderedApps(order: string[] = []) {
  const rank = (app: AppEntry) => (order.includes(app.key) ? order.indexOf(app.key) : order.length + appCatalogue.indexOf(app));
  return appCatalogue.toSorted((first, second) => rank(first) - rank(second));
}

export const enabledApps = (user: { features: string[]; appOrder?: string[] } | undefined) => orderedApps(user?.appOrder).filter((app) => user?.features.includes(app.key));

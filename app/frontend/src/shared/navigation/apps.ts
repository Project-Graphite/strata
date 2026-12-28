import type { IconName } from '../../ui';

interface Section {
  href: string;
  label: string;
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
    description: 'Organise personal or shared tasks with due dates, repeats and a board view.',
    icon: 'check-mark',
    href: '/tasks',
  },
  {
    key: 'agenda',
    label: 'Agenda',
    description: 'See events, connected calendars and due dates by day, week or month.',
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
    description: 'Organise, link and share nested pages or write a quick note.',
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
    description: 'Browse personal uploads and files attached in spaces.',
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
    description: 'Track accounts, transactions, budgets, recurring payments and net worth.',
    icon: 'wallet',
    href: '/spending',
    keep: 'month',
    sections: [
      { href: '/spending', label: 'Overview' },
      { href: '/spending/transactions', label: 'Transactions' },
      { href: '/spending/accounts', label: 'Accounts' },
      { href: '/spending/recurring', label: 'Recurring' },
      { href: '/spending/insights', label: 'Insights' },
    ],
  },
  {
    key: 'goals',
    label: 'Goals',
    description: 'Track monthly, quarterly or yearly goals with numbers, tasks and habits.',
    icon: 'target',
    href: '/goals',
  },
  {
    key: 'people',
    label: 'People',
    description: 'Track birthdays, gift ideas and shared events. Get birthday reminders a day ahead.',
    icon: 'users',
    href: '/people',
  },
  {
    key: 'recipes',
    label: 'Recipes and meals',
    description: 'Import recipes from links, plan weekly meals and create a shopping list.',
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
    description: 'Find items to archive or delete, tag new items automatically and get an optional weekly summary.',
    icon: 'sparkles',
    href: '/tidy',
    sections: [
      { href: '/tidy', label: 'In spaces' },
      { href: '/tidy/yours', label: 'Yours' },
      { href: '/tidy/history', label: 'History' },
    ],
  },
];

export function orderedApps(order: string[] = []) {
  const rank = (app: AppEntry) => (order.includes(app.key) ? order.indexOf(app.key) : order.length + appCatalogue.indexOf(app));
  return appCatalogue.toSorted((first, second) => rank(first) - rank(second));
}

export const enabledApps = (user: { features: string[]; appOrder?: string[] } | undefined) => orderedApps(user?.appOrder).filter((app) => user?.features.includes(app.key));

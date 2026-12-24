/**
 * Line icons (24×24, stroke only) for catalog categories, picked by keywords in the category name so
 * that new categories still get a sensible icon. Used by the home page tiles and the product image fallback.
 */
const ICONS: [RegExp, string][] = [
  [/processor|cpu/i, 'M7 7h10v10H7zM10 10h4v4h-4zM9 3v4M12 3v4M15 3v4M9 17v4M12 17v4M15 17v4M3 9h4M3 12h4M3 15h4M17 9h4M17 12h4M17 15h4'],
  [/graphics|gpu/i, 'M2 7h20v10H2zM5 17v3M8 17v3M11 17v3M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0M17 10h2M17 13h2'],
  [/motherboard/i, 'M4 3h16v18H4zM7 6h5v5H7zM15 6h2M15 9h2M7 14h10M7 17h10'],
  [/ram|memory/i, 'M2 8h20v8H2zM5 11h2v2H5zM9 11h2v2H9zM13 11h2v2h-2zM17 11h2v2h-2zM5 16v3M10 16v3M14 16v3M19 16v3'],
  [/storage|ssd|drive/i, 'M3 6h18v12H3zM6 15h.01M10 15h8M7 9h10'],
  [/power|psu|ups/i, 'M4 5h16v14H4zM12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6M13 7l-2 4h3l-2 4'],
  [/cabinet|case|prebuilt/i, 'M7 2h10v20H7zM10 6h4M10 9h4M12 17a1 1 0 1 0 0 .01'],
  [/cool|fan/i, 'M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0-18 0M12 12c0-4 2-6 4-6M12 12c4 0 6 2 6 4M12 12c0 4-2 6-4 6M12 12c-4 0-6-2-6-4'],
  [/monitor|display/i, 'M3 4h18v12H3zM8 20h8M12 16v4'],
  [/keyboard/i, 'M2 7h20v10H2zM6 10h.01M10 10h.01M14 10h.01M18 10h.01M7 14h10'],
  [/mouse pad/i, 'M3 6h18v12H3zM14 14l3 0'],
  [/mouse/i, 'M7 9a5 5 0 0 1 10 0v6a5 5 0 0 1-10 0zM12 4v5'],
  [/headset|audio|speaker/i, 'M4 15v-3a8 8 0 0 1 16 0v3M4 15h3v5H4zM17 15h3v5h-3z'],
  [/network|wi-?fi|router/i, 'M2 9a15 15 0 0 1 20 0M5 13a10 10 0 0 1 14 0M8.5 16.5a5 5 0 0 1 7 0M12 20h.01'],
  [/cable|accessor/i, 'M7 3v5M17 3v5M5 8h4v4a2 2 0 0 1-4 0zM15 8h4v4a2 2 0 0 1-4 0zM7 14v3a4 4 0 0 0 8 0v-3'],
];
const DEFAULT_ICON = 'M4 4h16v16H4zM9 9h6v6H9z';

export function categoryIcon(name: string | null | undefined): string {
  return ICONS.find(([pattern]) => pattern.test(name ?? ''))?.[1] ?? DEFAULT_ICON;
}

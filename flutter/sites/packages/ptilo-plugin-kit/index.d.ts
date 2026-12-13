import type { InfoContract } from 'breeze-plugin-kit';

export type ContentType = 'illustration' | 'manga' | 'novel' | 'ugoira'
  | 'video' | 'article' | 'gallery' | 'attachment';

export interface PageResult<T> {
  items: T[];
  hasNext: boolean;
  nextCursor?: string;
  nextOffset?: number;
  nextPage?: number;
  total?: number;
}

export type HomeFeed =
  | { id: 'latest'; method: 'search' }
  | { id: 'day' | 'week' | 'month'; method: 'popular' };

export interface SiteNavigation {
  id: 'home';
  views: readonly HomeFeed[];
}

export interface SiteExtension {
  apiVersion: 1;
  archetype: string;
  contentTypes: readonly ContentType[];
  capabilities: readonly string[];
  sorts?: readonly string[];
  navigation?: readonly SiteNavigation[];
}

export type SiteInfo = InfoContract & { ptilo?: SiteExtension };

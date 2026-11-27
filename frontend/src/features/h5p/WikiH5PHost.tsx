import {
  H5PHostProvider,
  type HostContext,
} from '@edifice.io/h5p-frontend/lib';
import { ReactNode, useMemo } from 'react';

/**
 * Where the H5P activities of a wiki page live: the wiki, then the page once it exists.
 * An activity belongs to this place, not to a user: the H5P service derives every right
 * on it from the wiki (read the page to play it, contribute to the wiki to create, edit
 * or delete it) and counts results per page.
 *
 * @param wikiId wiki holding the page
 * @param pageId page holding the activities; omitted while the page is being created
 */
export function getWikiHostContext(
  wikiId: string,
  pageId?: string,
): HostContext {
  return pageId
    ? { app: 'wiki', resource: wikiId, sub: pageId }
    : { app: 'wiki', resource: wikiId };
}

export interface WikiH5PHostProps {
  wikiId: string;
  /** Page id; omitted while the page is being created. */
  pageId?: string;
  children: ReactNode;
}

/**
 * Wraps the page editor (with its H5P modal) or the page reader so that the H5P blocks
 * below create, copy and play activities in this wiki page.
 */
export function WikiH5PHost({ wikiId, pageId, children }: WikiH5PHostProps) {
  const context = useMemo(
    () => getWikiHostContext(wikiId, pageId),
    [wikiId, pageId],
  );
  return <H5PHostProvider context={context}>{children}</H5PHostProvider>;
}

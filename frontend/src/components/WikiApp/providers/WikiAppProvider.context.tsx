import { createContext } from 'react';
import { AdditionalActions } from '../WikiApp';

export interface WikiAppContextProps {
  wikiId?: string;
  header?: boolean;
  additionalActions?: AdditionalActions;
  /** Surface of the exercises results, see `WikiAppProps.exercicesSurface`. */
  exercicesSurface?: string;
}

export const WikiAppContext = createContext<WikiAppContextProps | null>(null);

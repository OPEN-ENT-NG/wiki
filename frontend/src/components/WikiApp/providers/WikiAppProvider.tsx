import { AdditionalActions } from '../WikiApp';
import { WikiAppContext } from './WikiAppProvider.context';

export interface WikiAppProviderProps {
  wikiId?: string;
  header?: boolean;
  additionalActions?: AdditionalActions;
  exercicesSurface?: string;
  children: React.ReactNode;
}

export function WikiAppProvider({
  wikiId,
  header = true,
  additionalActions,
  exercicesSurface,
  children,
}: WikiAppProviderProps) {
  return (
    <WikiAppContext.Provider
      value={{ wikiId, header, additionalActions, exercicesSurface }}
    >
      {children}
    </WikiAppContext.Provider>
  );
}

export default WikiAppProvider;

export interface GenerateTraceRequestDto {
  wikiId: string;
  level: string;
  subject: string;
  sequence: string;
  keywords?: string;
}

export interface GenerateSequenceRequestDto {
  wikiId: string;
  schoolType: string;
  level: string;
  subject: string;
  content: string;
  seanceCount: number;
  seanceDuration: number;
  objectives: { verb: string; text: string }[];
  priorKnowledge?: string;
  hook?: string;
  difficulties?: string;
  inclusion?: string;
  jobFamily?: string;
}

export interface GenerateResponseDto {
  wikiId: string;
}

export interface GeneratedPageStructure {
  title: string;
}

export interface ImportPDFRequestDto {
  fileId: string;
  wikiId: string;
}

export interface ImportPDFResponseDto {
  wikiId: string;
}

export type ReferentielSchoolType =
  | 'college'
  | 'lycee_general_techno'
  | 'lycee_pro'
  | 'lycee_agricole';

export interface ReferentielSubject {
  value: string;
  image: string;
  sequences: string[];
}

export interface ReferentielFamily {
  value: string;
  subjects: ReferentielSubject[];
}

export type ReferentielLevel =
  | { value: string; subjects: ReferentielSubject[] }
  | { value: string; families: ReferentielFamily[] };

/**
 * School referentiel served by GET /wiki/assistant/referentiel:
 * school type → levels → (job families →) subjects → sequences
 */
export type ReferentielDto = Record<
  Exclude<ReferentielSchoolType, ''>,
  ReferentielLevel[]
>;

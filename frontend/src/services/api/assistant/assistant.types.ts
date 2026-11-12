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

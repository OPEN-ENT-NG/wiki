import {
  GenerateTraceRequestDto,
  ImportPDFRequestDto,
  ImportPDFResponseDto,
  GenerateSequenceRequestDto,
  GenerateResponseDto,
} from './assistant.types';
import { odeServices } from '@edifice.io/client';

/**
 * Services for Assistant API
 * @param baseURL app base URL
 * @returns services methods for Assistant API
 */
const createAIService = (baseURL: string) => ({
  /**
   * Generate the wiki pages and then the pages content.
   * @returns a Promise of PagesStructureResponse
   */
  async generateTrace(
    requestPayload: GenerateTraceRequestDto,
  ): Promise<GenerateResponseDto> {
    const response = await odeServices
      .http()
      .post<GenerateResponseDto>(`${baseURL}/generate`, requestPayload);
    return response;
  },

  /**
   * Generate the wiki sequence.
   * @returns a Promise of PagesStructureResponse
   */
  async generateSequence(
    requestPayload: GenerateSequenceRequestDto,
  ): Promise<GenerateResponseDto> {
    const response = await odeServices
      .http()
      .post<GenerateResponseDto>(
        `${baseURL}/generate-sequence`,
        requestPayload,
      );
    return response;
  },

  /**
   * Post the pdf import for AI Course generation
   * @param requestPayload the request payload
   * @returns
   */
  async importPDF(
    requestPayload: ImportPDFRequestDto,
  ): Promise<ImportPDFResponseDto> {
    const response = await odeServices
      .http()
      .post<ImportPDFResponseDto>(`${baseURL}/pdfimport`, requestPayload);
    return response;
  },
});

export const baseURL = '/wiki';
export const AIService = createAIService(baseURL);

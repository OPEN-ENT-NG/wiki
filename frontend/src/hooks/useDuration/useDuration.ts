import { useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';

export const useDuration = () => {
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  /**
   * Format minutes time in a more human readable format, ex:
   * 45 -> "45 minutes", 60 -> "1 heure", 90 -> "1 heure 30 minutes", 120 -> "2 heures"
   *
   * @param totalMinutes time to format in minutes
   * @returns a human readable string
   */
  const formatMinutes = (totalMinutes: number) => {
    const hours = Math.floor(totalMinutes / 60);
    const minutes = totalMinutes % 60;

    const parts: string[] = [];
    if (hours > 0) {
      parts.push(
        hours === 1
          ? `${hours} ${t('wiki.assistant.ai.form.sequence.duration.hour', 'heure')}`
          : `${hours} ${t('wiki.assistant.ai.form.sequence.duration.hours', 'heures')}`,
      );
    }
    if (minutes > 0) {
      parts.push(
        `${minutes} ${t('wiki.assistant.ai.form.sequence.duration.minutes', 'minutes')}`,
      );
    }
    return parts.join(' ');
  };

  return {
    formatMinutes,
  };
};

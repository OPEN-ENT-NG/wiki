import { FormControl, TextArea, useEdificeClient } from '@edifice.io/react';
import AIFormFieldLayout from '../../AIFormFieldLayout/AIFormFieldLayout';
import { useTranslation } from 'react-i18next';
import { MAX_AI_OPTIONAL_FIELDS_LENGTH } from '~/config';
import { Controller, useFormContext } from 'react-hook-form';

export interface AIFormDifficultiesValues {
  difficulties: string;
}

export interface AIFormDifficultiesProps {
  positionNumber?: number;
  onChangeDifficulties?: (difficulties: string) => void;
}

const AIFormDifficulties = ({
  positionNumber,
  onChangeDifficulties,
}: AIFormDifficultiesProps) => {
  const { control } = useFormContext<AIFormDifficultiesValues>();
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <AIFormFieldLayout
      positionNumber={positionNumber}
      title={t(
        'wiki.assistant.ai.form.difficulties.title',
        'Difficultés fréquentes',
      )}
      description={t(
        'wiki.assistant.ai.form.difficulties.description',
        'Les points sur lesquels les élèves butent souvent.',
      )}
      withBorder={true}
    >
      <Controller
        name="difficulties"
        control={control}
        rules={{ required: false, maxLength: MAX_AI_OPTIONAL_FIELDS_LENGTH }}
        render={({ field: { value, onChange } }) => (
          <FormControl id="ai-form-difficulties" isOptional>
            <TextArea
              data-testid="ai-form-difficulties-textarea"
              placeholder={t(
                'wiki.assistant.ai.form.difficulties.textarea.placeholder',
                'Ex. : confusion fréquente entre mitose et méiose, difficulté à se représenter les chromosomes...',
              )}
              size="md"
              maxLength={MAX_AI_OPTIONAL_FIELDS_LENGTH}
              showCounter
              value={value}
              onChange={(event) => {
                onChange(event);
                onChangeDifficulties?.(event.target.value);
              }}
            />
          </FormControl>
        )}
      />
    </AIFormFieldLayout>
  );
};

export default AIFormDifficulties;

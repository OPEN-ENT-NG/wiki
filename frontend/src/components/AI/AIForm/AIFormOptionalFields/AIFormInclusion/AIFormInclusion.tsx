import { FormControl, TextArea, useEdificeClient } from '@edifice.io/react';
import AIFormFieldLayout from '../../AIFormFieldLayout/AIFormFieldLayout';
import { useTranslation } from 'react-i18next';
import { MAX_AI_OPTIONAL_FIELDS_LENGTH } from '~/config';
import { Controller, useFormContext } from 'react-hook-form';

export interface AIFormInclusionValues {
  inclusion: string;
}

export interface AIFormInclusionProps {
  positionNumber?: number;
  onChangeInclusion?: (inclusion: string) => void;
}

const AIFormInclusion = ({
  positionNumber,
  onChangeInclusion,
}: AIFormInclusionProps) => {
  const { control } = useFormContext<AIFormInclusionValues>();
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <AIFormFieldLayout
      positionNumber={positionNumber}
      title={t(
        'wiki.assistant.ai.form.inclusion.title',
        'Inclusion et différenciation',
      )}
      description={t(
        'wiki.assistant.ai.form.inclusion.description',
        "Pour des suggestions d'adaptation intégrées au plan (formulation, variantes d'activité).",
      )}
      withBorder={true}
    >
      <Controller
        name="inclusion"
        control={control}
        rules={{ required: false, maxLength: MAX_AI_OPTIONAL_FIELDS_LENGTH }}
        render={({ field: { value, onChange } }) => (
          <FormControl id="ai-form-inclusion" isOptional>
            <TextArea
              data-testid="ai-form-inclusion-textarea"
              placeholder={t(
                'wiki.assistant.ai.form.inclusion.textarea.placeholder',
                "Ex. : Élèves allophones, présence d'un AESH, écarts de niveau importants dans la classe...",
              )}
              size="md"
              maxLength={MAX_AI_OPTIONAL_FIELDS_LENGTH}
              showCounter
              value={value}
              onChange={(event) => {
                onChange(event);
                onChangeInclusion?.(event.target.value);
              }}
            />
          </FormControl>
        )}
      />
    </AIFormFieldLayout>
  );
};

export default AIFormInclusion;

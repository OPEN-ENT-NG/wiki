import { FormControl, TextArea, useEdificeClient } from '@edifice.io/react';
import AIFormFieldLayout from '../../AIFormFieldLayout/AIFormFieldLayout';
import { MAX_AI_OPTIONAL_FIELDS_LENGTH } from '~/config';
import { Controller, useFormContext } from 'react-hook-form';
import { useTranslation } from 'react-i18next';

export interface AIFormAccrocheValues {
  accroche: string;
}

export interface AIFormAccrocheProps {
  positionNumber?: number;
  onChangeAccroche?: (accroche: string) => void;
}

const AIFormAccroche = ({
  positionNumber,
  onChangeAccroche,
}: AIFormAccrocheProps) => {
  const { control } = useFormContext<AIFormAccrocheValues>();
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <AIFormFieldLayout
      positionNumber={positionNumber}
      title={t(
        'wiki.assistant.ai.form.accroche.title',
        'Accroche de la séquence',
      )}
      description={t(
        'wiki.assistant.ai.form.accroche.description',
        'L\'accroche initiale : la "situation" qui éveille l\'intérêt des élèves, qui aide à déclencher leur mise en action et leur participation.',
      )}
      withBorder={true}
    >
      <Controller
        name="accroche"
        control={control}
        rules={{ required: false, maxLength: MAX_AI_OPTIONAL_FIELDS_LENGTH }}
        render={({ field: { value, onChange } }) => (
          <FormControl id="ai-form-accroche" isOptional>
            <TextArea
              data-testid="ai-form-accroche-textarea"
              placeholder={t(
                'wiki.assistant.ai.form.accroche.textarea.placeholder',
                "Ex. : Partir d'une photo de jumeaux et demander pourquoi ils se ressemblent",
              )}
              size="md"
              maxLength={MAX_AI_OPTIONAL_FIELDS_LENGTH}
              showCounter
              value={value}
              onChange={(event) => {
                onChange(event);
                onChangeAccroche?.(event.target.value);
              }}
            />
          </FormControl>
        )}
      />
    </AIFormFieldLayout>
  );
};

export default AIFormAccroche;

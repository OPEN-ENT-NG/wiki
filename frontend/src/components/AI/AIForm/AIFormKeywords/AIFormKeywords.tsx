import { FormControl, Input, useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import AIFormFieldLayout from '../AIFormFieldLayout/AIFormFieldLayout';
import { Controller, useFormContext } from 'react-hook-form';

export interface AIFormKeywordsValues {
  keywords: string;
}

export interface AIFormKeywordsProps {
  positionNumber?: number;
  onChange?: (keywords: string) => void;
}

const AIFormKeywords = ({
  positionNumber,
  onChange: onChangeKeywords,
}: AIFormKeywordsProps) => {
  const { control } = useFormContext<AIFormKeywordsValues>();

  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <AIFormFieldLayout
      title={t(
        'wiki.assistant.ai.step2.keywords.input.label',
        'Accroche de la séquence',
      )}
      description={t(
        'wiki.assistant.ai.step2.keywords.legend',
        'Le contenu généré sera personnalisé en fonction de ces informations',
      )}
      withBorder={true}
      positionNumber={positionNumber}
    >
      <Controller
        name="keywords"
        control={control}
        rules={{ required: false, maxLength: 80 }}
        render={({ field: { value, onChange } }) => (
          <FormControl id="keywords" className="mb-24" isOptional>
            <Input
              data-testid="communities-create-input-title"
              type="text"
              value={value}
              size="md"
              maxLength={80}
              placeholder={t(
                'wiki.assistant.ai.step2.keywords.input.placeholder',
                {
                  ns: appCode,
                },
              )}
              showCounter
              onChange={(event) => {
                onChange(event);
                onChangeKeywords?.(event.target.value);
              }}
            />
          </FormControl>
        )}
      />
    </AIFormFieldLayout>
  );
};

export default AIFormKeywords;

import { Grid, useEdificeClient } from '@edifice.io/react';
import { Controller, useFormContext } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import SimpleRadioCard from '~/components/SimpleRadioCard/SimpleRadioCard';
import AIFormFieldLayout from '../AIFormFieldLayout/AIFormFieldLayout';
import { ChangeEvent } from 'react';

export interface AIFormLevelValues {
  level: string;
}

export interface AIFormLevelProps {
  data: string[];
  positionNumber?: number;
  onChange: (event: ChangeEvent<HTMLInputElement>) => void;
}

const AIFormLevel = ({
  data,
  positionNumber,
  onChange: onLevelChange,
}: AIFormLevelProps) => {
  const { control } = useFormContext<AIFormLevelValues>();
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <AIFormFieldLayout
      title={t('wiki.assistant.ai.step1.level')}
      positionNumber={positionNumber}
    >
      {/* A single Controller for the field: one Controller per option would share the
          "level" registration, and unmounting one of them marks the whole field as unmounted
          (then ignored by validation) */}
      <Controller
        name="level"
        control={control}
        rules={{ required: true }}
        render={({ field: { value, onChange } }) => (
          <Grid className="gap-8">
            {data.map((level) => (
              <Grid.Col key={level} sm="2" xl="3">
                <SimpleRadioCard
                  data-testid="ai-form-level-radio"
                  label={level}
                  value={level}
                  groupName="level"
                  selectedValue={value}
                  onChange={(v) => {
                    onChange(v);
                    onLevelChange(v);
                  }}
                />
              </Grid.Col>
            ))}
          </Grid>
        )}
      />
    </AIFormFieldLayout>
  );
};

export default AIFormLevel;

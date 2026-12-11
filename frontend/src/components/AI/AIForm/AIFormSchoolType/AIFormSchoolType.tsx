import { Grid, useEdificeClient } from '@edifice.io/react';
import { Controller, useFormContext } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import SimpleRadioCard from '~/components/SimpleRadioCard/SimpleRadioCard';
import AIFormFieldLayout from '../AIFormFieldLayout/AIFormFieldLayout';
import { ReferentielSchoolTypeValue } from '~/services/api/assistant/assistant.types';

export type SchoolTypeValue = '' | ReferentielSchoolTypeValue;

export interface AIFormSchoolTypeValues {
  schoolType: SchoolTypeValue;
}

export interface AIFormSchoolTypeProps {
  data: SchoolTypeValue[];
  positionNumber?: number;
  onChange: (schoolTypeValue: SchoolTypeValue) => void;
}

const AIFormSchoolType = ({
  data,
  positionNumber,
  onChange: onSchoolTypeChange,
}: AIFormSchoolTypeProps) => {
  const { control } = useFormContext<AIFormSchoolTypeValues>();
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <AIFormFieldLayout
      title={t('wiki.assistant.ai.step1.schoolType', "Type d'établissement")}
      positionNumber={positionNumber}
    >
      {/* A single Controller for the field (see AIFormLevel) */}
      <Controller
        name="schoolType"
        control={control}
        rules={{ required: true }}
        render={({ field: { value, onChange } }) => (
          <Grid className="gap-8">
            {data.map((schoolType) => (
              <Grid.Col key={schoolType} sm="2" xl="3">
                <SimpleRadioCard
                  data-testid="ai-form-schoolType"
                  label={t(schoolType)}
                  value={schoolType}
                  groupName="schoolType"
                  selectedValue={value}
                  onChange={() => {
                    onChange(schoolType);
                    onSchoolTypeChange(schoolType);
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

export default AIFormSchoolType;

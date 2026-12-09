import { Flex, useEdificeClient } from '@edifice.io/react';
import { Controller, useFormContext } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import SimpleRadioCard from '~/components/SimpleRadioCard/SimpleRadioCard';
import AIFormFieldLayout from '../AIFormFieldLayout/AIFormFieldLayout';
import { ReferentielSchoolType } from '~/services/api/assistant/assistant.types';

export type SchoolTypeValue = '' | ReferentielSchoolType;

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
      <Flex gap="8">
        {data.map((schoolType) => (
          <Controller
            key={schoolType}
            name="schoolType"
            control={control}
            rules={{ required: true }}
            render={({ field: { value, onChange } }) => (
              <SimpleRadioCard
                label={t(schoolType)}
                value={schoolType}
                groupName="schoolType"
                selectedValue={value}
                onChange={() => {
                  onChange(schoolType);
                  onSchoolTypeChange(schoolType);
                }}
              />
            )}
          />
        ))}
      </Flex>
    </AIFormFieldLayout>
  );
};

export default AIFormSchoolType;

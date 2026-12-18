import { Dropdown, useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import AIFormFieldLayout from '../AIFormFieldLayout/AIFormFieldLayout';
import { Controller, useFormContext } from 'react-hook-form';

export interface AIFormJobFamily {
  jobFamily: string;
}

export interface AIFormJobFamilyProps {
  data: string[];
  positionNumber?: number;
  onChange: (jobFamily: string) => void;
}

export const AIFormJobFamily = ({
  data,
  positionNumber,
  onChange: handleJobFamilyChange,
}: AIFormJobFamilyProps) => {
  const { control } = useFormContext<AIFormJobFamily>();
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <AIFormFieldLayout
      title={t(
        'wiki.assistant.ai.form.jobFamily.title',
        'Famille de métier ou diplôme',
      )}
      positionNumber={positionNumber}
    >
      <Controller
        name="jobFamily"
        control={control}
        rules={{ required: true }}
        render={({ field: { value, onChange } }) => (
          <Dropdown block data-testid="ai-form-jobFamily-dropdown">
            <Dropdown.Trigger
              size="md"
              label={
                value ||
                t(
                  'wiki.assistant.ai.form.jobFamily.dropdown',
                  '-- Choisir une famille de métier ou diplôme --',
                )
              }
            />
            <Dropdown.Menu role="listbox">
              {data.map((jobFamily) => (
                <Dropdown.Item
                  key={jobFamily}
                  type="action"
                  onClick={() => {
                    onChange(jobFamily);
                    handleJobFamilyChange(jobFamily);
                  }}
                >
                  {jobFamily}
                </Dropdown.Item>
              ))}
            </Dropdown.Menu>
          </Dropdown>
        )}
      />
    </AIFormFieldLayout>
  );
};

export default AIFormJobFamily;

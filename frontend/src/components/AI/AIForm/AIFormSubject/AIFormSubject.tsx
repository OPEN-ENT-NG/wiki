import { Button, Flex, Grid, useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import { Controller, useFormContext } from 'react-hook-form';
import SimpleRadioCard from '~/components/SimpleRadioCard/SimpleRadioCard';
import { IconQuestion } from '@edifice.io/react/icons';
import AIFormFieldLayout from '../AIFormFieldLayout/AIFormFieldLayout';
import './AIFormSubject.css';
import { ChangeEvent } from 'react';

export interface AIFormSubjectValues {
  subject: string;
}

export interface AIFormSubjectProps {
  data: string[];
  positionNumber?: number;
  onChange: (event: ChangeEvent<HTMLInputElement>) => void;
}

const AIFormSubject = ({
  data,
  positionNumber,
  onChange: handleSubjectChange,
}: AIFormSubjectProps) => {
  const { control } = useFormContext<AIFormSubjectValues>();
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  const handleSubjectSuggestionClick = () => {
    window.open(
      'https://survey.edifice.io/index.php/679298?newtest=Y&lang=fr',
      '_blank',
    );
  };

  return (
    <AIFormFieldLayout
      title={t('wiki.assistant.ai.step1.subject', { ns: appCode })}
      positionNumber={positionNumber}
    >
      <Grid className="ai-form-subjects gap-12">
        {data.map((subject) => (
          <Grid.Col key={subject} sm="2" md="4">
            <Controller
              key={subject}
              name="subject"
              control={control}
              rules={{ required: true }}
              render={({ field: { value, onChange } }) => (
                <SimpleRadioCard
                  label={subject}
                  value={subject}
                  // TODO image={}
                  groupName="subject"
                  selectedValue={value}
                  onChange={(v) => {
                    onChange(v);
                    handleSubjectChange(v);
                  }}
                />
              )}
            />
          </Grid.Col>
        ))}
      </Grid>

      {/* Subject suggestion "card" button */}
      <Flex>
        <Button
          variant="outline"
          color="tertiary"
          leftIcon={<IconQuestion />}
          onClick={handleSubjectSuggestionClick}
          className="border-gray-400 mt-12"
          style={{ height: '65px' }}
        >
          {t('wiki.assistant.ai.step1.subject.suggestion', {
            ns: appCode,
          })}
        </Button>
      </Flex>
    </AIFormFieldLayout>
  );
};

export default AIFormSubject;

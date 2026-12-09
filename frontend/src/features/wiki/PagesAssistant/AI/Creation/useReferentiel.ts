import { useQuery } from '@tanstack/react-query';
import { SchoolTypeValue } from '~/components/AI/AIForm/AIFormSchoolType/AIFormSchoolType';
import { AIService } from '~/services/api/assistant/assistant.service';
import { ReferentielSubject } from '~/services/api/assistant/assistant.types';

export interface FormValues {
  schoolType: SchoolTypeValue;
  level: string;
  jobFamily: string;
  subject: string;
}

export const useReferentiel = (formValues: FormValues) => {
  // Referentiel fetched once from the backend (it only changes on redeploy)
  const { data: referentiel } = useQuery({
    queryKey: ['assistant', 'referentiel'],
    queryFn: AIService.getReferentiel,
    staleTime: Infinity,
  });

  // School type values (ex: "college", "lycee_pro", ...)
  const schoolTypeValues: SchoolTypeValue[] = Object.keys(
    referentiel ?? {},
  ) as SchoolTypeValue[];

  // Data corresponding to the Selected School Type
  const selectedSchoolData = formValues.schoolType
    ? referentiel?.[formValues.schoolType]
    : undefined;

  // Selected level
  const selectedLevel = selectedSchoolData?.find(
    (level) => level.value === formValues.level,
  );

  // Level values (ex: "6ème", "5ème", "4ème", ...)
  let levelValues: string[] = [];
  if (formValues.schoolType) {
    levelValues =
      selectedSchoolData?.map((schoolType) => {
        return schoolType.value;
      }) ?? [];
  }

  // JobFamily values ("Tronc commun", "Métiers de la construction durable, du bâtiment et des travaux publics", ...)
  const hasJobFamilyData = selectedLevel && 'families' in selectedLevel;
  const hasNoJobFamilyData = selectedLevel && 'subjects' in selectedLevel;

  const jobFamilies: string[] =
    (hasJobFamilyData &&
      selectedLevel.families.map((family) => family.value)) ||
    [];

  const selectedJobFamily = hasJobFamilyData
    ? selectedLevel.families.find(
        (family) => family.value === formValues.jobFamily,
      )
    : undefined;

  // Subject values ("Maths", "Français", "SVT", ...)
  const subjectValues =
    (formValues.schoolType && formValues.level && hasNoJobFamilyData
      ? selectedLevel.subjects.map((subject) => subject.value)
      : selectedJobFamily?.subjects.map((subject) => subject.value)) || [];

  // Sequence values (ex: "Les nombres entiers et décimaux", "Les fractions", ...)
  let selectedSubject: ReferentielSubject | undefined = undefined;
  if (hasJobFamilyData && selectedJobFamily) {
    selectedSubject =
      selectedJobFamily &&
      selectedJobFamily.subjects.find(
        (subject) => subject.value === formValues.subject,
      );
  } else if (hasNoJobFamilyData) {
    selectedSubject = selectedLevel?.subjects.find(
      (subject) => subject.value === formValues.subject,
    );
  }
  const sequenceValues = selectedSubject?.sequences ?? [];

  return {
    schoolTypeValues,
    levelValues,
    jobFamilies,
    subjectValues,
    sequenceValues,
  };
};

import { SchoolTypeValue } from '~/components/AI/AIForm/AIFormSchoolType/useAIFormSchoolType';
import { useSequenceFormValuesStore } from '~/store/assistant/sequence/sequenceStore';
import referentielJson from './referentiel_2026-2027.json';

export const useReferentiel = () => {
  // get the Form Values from the Store
  const formValues = useSequenceFormValuesStore();

  // School type values (ex: "college", "lycee_pro", ...)
  const schoolTypeValues: SchoolTypeValue[] = Object.keys(
    referentielJson,
  ) as SchoolTypeValue[];
  console.log(schoolTypeValues);

  // Data corresponding to the Selected School Type
  const selectedSchoolTypeAsKey =
    formValues.schoolType as keyof typeof referentielJson;
  const selectedSchoolData = referentielJson[selectedSchoolTypeAsKey];

  // Selected level
  const selectedLevel = selectedSchoolData?.find(
    (level) => level.value === formValues.level,
  );

  // Level values (ex: "6ème", "5ème", "4ème", ...)
  let levelValues: string[] = [];
  if (formValues.schoolType) {
    levelValues = selectedSchoolData?.map((schoolType) => {
      return schoolType.value;
    });
  }
  console.log('levelValues', levelValues);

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
  console.log('subjectValues', subjectValues);

  // Sequence values (ex: "Les nombres entiers et décimaux", "Les fractions", ...)
  let selectedSubject = null;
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
  console.log('sequenceValues', sequenceValues);

  return {
    schoolTypeValues,
    levelValues,
    jobFamilies,
    subjectValues,
    sequenceValues,
  };
};

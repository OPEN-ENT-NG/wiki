export const useNumberStepper = ({
  value,
  possibleValues,
  min,
  max,
  step,
  disabled,
  readOnly,
  onChange,
}: {
  value: number;
  possibleValues: number[] | undefined;
  min: number | undefined;
  max: number | undefined;
  step: number;
  disabled: boolean | undefined;
  readOnly: boolean | undefined;
  onChange: (value: number) => void;
}) => {
  // Returns previous value or undefined if no previous value (min reached)
  const getPreviousValue = (): number | undefined => {
    // if possibleValues stepper
    if (possibleValues) {
      return possibleValues.filter((v) => v < value).pop();
    }

    // if range stepper (min, max, step)
    const lower = min ?? -Infinity;
    return value > lower ? Math.max(value - step, lower) : undefined;
  };

  // Returns next value or undefined if no next value (max reached)
  const getNextValue = (): number | undefined => {
    if (possibleValues) {
      return possibleValues.find((v) => v > value);
    }
    const upper = max ?? Infinity;
    return value < upper ? Math.min(value + step, upper) : undefined;
  };

  const previousValue = getPreviousValue();
  const nextValue = getNextValue();

  const changeValue = (newValue: number | undefined) => {
    if (disabled || readOnly || newValue === undefined) return;
    onChange(newValue);
  };

  return {
    previousValue,
    nextValue,
    changeValue,
  };
};

import { IconMinus, IconPlus } from '@edifice.io/react/icons';
import { forwardRef, InputHTMLAttributes } from 'react';
import './NumberStepper.css';
import { useNumberStepper } from './useNumberStepper';

interface NumberStepperBaseProps extends Omit<
  InputHTMLAttributes<HTMLInputElement>,
  'type' | 'value' | 'defaultValue' | 'onChange' | 'min' | 'max' | 'step'
> {
  value: number;
  decrementLabel: string;
  incrementLabel: string;
  formatValue?: (value: number) => string;
  onChange: (value: number) => void;
}

/** Free numeric range, moved by `step`. */
interface NumberStepperRangeProps extends NumberStepperBaseProps {
  min: number;
  max: number;
  step?: number;
  possibleValues?: never;
}

/** Fixed list of values (sorted ascending), moved one item at a time. */
interface NumberStepperValuesProps extends NumberStepperBaseProps {
  possibleValues: number[];
  min?: never;
  max?: never;
  step?: never;
}

export type NumberStepperProps =
  | NumberStepperRangeProps
  | NumberStepperValuesProps;

export const NumberStepper = forwardRef<HTMLInputElement, NumberStepperProps>(
  ({
    id,
    value,
    possibleValues,
    min,
    max,
    step = 1,
    decrementLabel,
    incrementLabel,
    disabled,
    readOnly,
    name,
    formatValue = String,
    onChange,
  }) => {
    const { previousValue, nextValue, changeValue } = useNumberStepper({
      value,
      possibleValues,
      min,
      max,
      step,
      disabled,
      readOnly,
      onChange,
    });
    return (
      <div className="number-stepper">
        <button
          data-testid={`number-stepper-minus-${id}`}
          type="button"
          className="number-stepper__button"
          aria-label={decrementLabel}
          title={decrementLabel}
          disabled={disabled || readOnly || previousValue === undefined}
          onClick={() => changeValue(previousValue)}
        >
          <IconMinus aria-hidden="true" />
        </button>
        <span className="number-stepper__label">{formatValue(value)}</span>
        {name && (
          <input type="hidden" name={name} value={value} disabled={disabled} />
        )}
        <button
          data-testid={`number-stepper-plus-${id}`}
          type="button"
          className="number-stepper__button"
          aria-label={incrementLabel}
          title={incrementLabel}
          disabled={disabled || readOnly || nextValue === undefined}
          onClick={() => changeValue(nextValue)}
        >
          <IconPlus aria-hidden="true" />
        </button>
      </div>
    );
  },
);

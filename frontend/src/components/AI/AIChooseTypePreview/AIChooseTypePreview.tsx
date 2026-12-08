import './AIChooseTypePreview.css';

export interface AIChooseTypePreviewProps {
  title: string;
}

export const AIChooseTypePreview = ({ title }: AIChooseTypePreviewProps) => {
  return (
    <div className="ai-choose-type-preview">
      <span className="ai-choose-type-preview__title">{title}</span>
      <div aria-hidden="true" className="ai-choose-type-preview__line" />
      <div
        aria-hidden="true"
        className="ai-choose-type-preview__line ai-choose-type-preview__line--short"
      />
    </div>
  );
};

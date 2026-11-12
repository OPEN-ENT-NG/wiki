import './AIChooseTypePreview.css';

export interface AIChooseTypePreviewProps {
  title: string;
}

export const AIChooseTypePreview = ({ title }: AIChooseTypePreviewProps) => {
  return (
    <div className="ai-chooseType-preview">
      <span className="ai-chooseType-preview__title">{title}</span>
      <div className="ai-chooseType-preview__body-line1">&nbsp;</div>
      <div className="ai-chooseType-preview__body-line2">&nbsp;</div>
    </div>
  );
};

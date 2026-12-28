import React, { useEffect, useRef, useState } from 'react';
import { useParams } from 'react-router-dom';
import { Card } from 'primereact/card';
import { InputText } from 'primereact/inputtext';
import { Button } from 'primereact/button';
import { Toast } from 'primereact/toast';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { SurveyDefinitionDto } from '../api/types';

export const SurveyPage: React.FC = () => {
  const { surveyKey = '' } = useParams();
  const toast = useRef<Toast>(null);

  const [survey, setSurvey] = useState<SurveyDefinitionDto | null>(null);
  const [answers, setAnswers] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!surveyKey) return;
    void fmsApi
      .getSurvey(surveyKey)
      .then((res) => {
        setSurvey(res);
        const initial: Record<string, string> = {};
        if (res.answers) {
          for (const [k, v] of Object.entries(res.answers)) {
            initial[k] = v != null ? String(v) : '';
          }
        }
        setAnswers(initial);
      })
      .catch((err) => {
        const detail =
          err instanceof ApiClientError ? err.message : 'Anket yüklenirken bir hata oluştu.';
        toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
      });
  }, [surveyKey]);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!surveyKey) return;
    setSaving(true);
    try {
      await fmsApi.saveSurveyAnswers(surveyKey, answers);
      toast.current?.show({
        severity: 'success',
        summary: 'Kaydedildi',
        detail: 'Anket yanıtlarınız kaydedildi.',
        life: 3000,
      });
    } catch (err) {
      const detail =
        err instanceof ApiClientError ? err.message : 'Anket kaydedilirken bir hata oluştu.';
      toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
    } finally {
      setSaving(false);
    }
  };

  return (
    <Card
      title={survey?.title || `Anket: ${surveyKey}`}
      subTitle={survey?.description || `/api/v1/surveys/${surveyKey}`}
      style={{ maxWidth: '48rem' }}
    >
      <Toast ref={toast} />
      <form onSubmit={handleSave} className="flex flex-column gap-3">
        {(survey?.questions || []).map((q, idx) => {
          const key = q.key || q.id || `q_${idx}`;
          return (
            <div key={key} className="flex flex-column gap-1">
              <label htmlFor={`srv_${key}`} className="font-medium text-800">
                {q.label || q.question || key}
              </label>
              <InputText
                id={`srv_${key}`}
                value={answers[key] || ''}
                onChange={(e) => setAnswers((prev) => ({ ...prev, [key]: e.target.value }))}
              />
            </div>
          );
        })}

        {(survey?.questions || []).length === 0 && (
          <p className="text-600 m-0">Bu anket için soru tanımı bulunamadı.</p>
        )}

        <div className="flex justify-content-end">
          <Button type="submit" label="Yanıtları Kaydet" icon="pi pi-check" loading={saving} />
        </div>
      </form>
    </Card>
  );
};

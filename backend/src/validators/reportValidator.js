import Joi from 'joi';

export const reportIdParamSchema = Joi.object({
  reportId: Joi.number().integer().positive().required().messages({
    'number.base': 'ID báo cáo không hợp lệ',
    'any.required': 'Thiếu ID báo cáo',
  }),
});

export const feedbackBodySchema = Joi.object({
  actual_wait_sec: Joi.number().integer().min(1).max(86400).required().messages({
    'number.base': 'Thời gian chờ thực tế phải là số nguyên (giây)',
    'number.min': 'Thời gian chờ thực tế phải lớn hơn 0 giây',
    'number.max': 'Thời gian chờ thực tế vượt quá giới hạn hợp lệ',
    'any.required': 'Thiếu thời gian chờ thực tế (actual_wait_sec)',
  }),
});
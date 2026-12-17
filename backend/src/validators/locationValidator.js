import Joi from 'joi';

const VALID_CATEGORIES = ['FNB_DRINK', 'CANTEEN_FOOD', 'ADMIN_DESK'];

export const resolveAndEstimateSchema = Joi.object({
  lat: Joi.number().min(-90).max(90).required().messages({
    'number.base': 'Vĩ độ (lat) phải là số',
    'number.min': 'Vĩ độ (lat) không hợp lệ',
    'number.max': 'Vĩ độ (lat) không hợp lệ',
    'any.required': 'Thiếu tọa độ vĩ độ (lat)',
  }),
  lng: Joi.number().min(-180).max(180).required().messages({
    'number.base': 'Kinh độ (lng) phải là số',
    'number.min': 'Kinh độ (lng) không hợp lệ',
    'number.max': 'Kinh độ (lng) không hợp lệ',
    'any.required': 'Thiếu tọa độ kinh độ (lng)',
  }),
  ai_count: Joi.number().integer().min(0).max(500).required().messages({
    'number.base': 'Số người AI đếm phải là số nguyên',
    'number.min': 'Số người AI đếm không được âm',
    'any.required': 'Thiếu trường ai_count',
  }),
  confirmed_count: Joi.number().integer().min(0).max(500).required().messages({
    'number.base': 'Số người xác nhận phải là số nguyên',
    'number.min': 'Số người xác nhận không được âm',
    'any.required': 'Thiếu trường confirmed_count',
  }),
  detector_model: Joi.string().trim().max(64).optional().default('efficientdet_lite2_fp32'),
  embedding_vector: Joi.array()
    .items(Joi.number())
    .min(128)
    .max(2048)
    .allow(null)
    .optional()
    .default(null)
    .messages({
      'array.base': 'embedding_vector phải là mảng số thực hoặc null',
      'array.min': 'Kích thước embedding_vector quá nhỏ (tối thiểu 128 chiều)',
      'array.max': 'Kích thước embedding_vector vượt quá giới hạn (tối đa 2048 chiều)',
    }),
  embedder_version: Joi.string()
    .trim()
    .max(64)
    .allow(null, '')
    .optional()
    .default('mobilenet_v3_large_1280'),
  suggested_category: Joi.string()
    .valid(...VALID_CATEGORIES)
    .optional()
    .default('FNB_DRINK')
    .messages({
      'any.only': `Nhóm quầy phải thuộc một trong các giá trị: ${VALID_CATEGORIES.join(', ')}`,
    }),
  location_name: Joi.string().trim().min(2).max(150).allow(null, '').optional(),
});

export const confirmOverrideSchema = Joi.object({
  report_id: Joi.number().integer().positive().required().messages({
    'number.base': 'report_id phải là số nguyên dương',
    'any.required': 'Thiếu mã lượt quét (report_id)',
  }),
  selected_location_id: Joi.number().integer().positive().allow(null).optional(),
  new_location_name: Joi.string().trim().min(2).max(150).allow(null, '').optional(),
  category_id: Joi.string()
    .valid(...VALID_CATEGORIES)
    .optional()
    .default('FNB_DRINK'),
  embedding_vector: Joi.array().items(Joi.number()).min(128).max(2048).allow(null).optional(),
  embedder_version: Joi.string().trim().max(64).optional(),
  lat: Joi.number().min(-90).max(90).optional(),
  lng: Joi.number().min(-180).max(180).optional(),
})
  .or('selected_location_id', 'new_location_name', { isPresent: (value) => value != null && value !== '' })
  .and('lat', 'lng')
  .messages({
    'object.missing': 'Vui lòng chọn một quầy trong danh sách gợi ý hoặc nhập tên quầy mới',
  });

export const nearbyQuerySchema = Joi.object({
  lat: Joi.number().min(-90).max(90).required().messages({
    'any.required': 'Thiếu tham số truy vấn lat',
  }),
  lng: Joi.number().min(-180).max(180).required().messages({
    'any.required': 'Thiếu tham số truy vấn lng',
  }),
  radius_km: Joi.number().min(0.1).max(20).optional().default(5.0),
});

export const locationIdParamSchema = Joi.object({
  id: Joi.number().integer().positive().required().messages({
    'number.base': 'ID địa điểm không hợp lệ',
    'any.required': 'Thiếu ID địa điểm',
  }),
});

export const historyQuerySchema = Joi.object({
  limit: Joi.number().integer().min(1).max(50).optional().default(10),
});

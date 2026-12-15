import { AppError } from '../utils/AppError.js';

/**
 * Middleware kiểm tra dữ liệu đầu vào bằng Joi Schema
 * @param {import('joi').ObjectSchema} schema
 * @param {'body' | 'query' | 'params'} source
 */
export function validate(schema, source = 'body') {
  return (req, res, next) => {
    const { error, value } = schema.validate(req[source], {
      abortEarly: false,
      stripUnknown: true,
      convert: true,
    });

    if (error) {
      const details = error.details.map((item) => ({
        field: item.path.join('.'),
        message: item.message,
      }));

      return next(
        new AppError('Dữ liệu đầu vào không hợp lệ', 400, 'VALIDATION_ERROR', details)
      );
    }

    req[source] = value;
    return next();
  };
}
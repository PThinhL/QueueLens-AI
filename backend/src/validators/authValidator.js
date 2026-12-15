import Joi from 'joi';

const recoveryEmail = Joi.string().trim().lowercase().email().max(150).required();
export const socialEmailSchema = recoveryEmail;

export const socialExchangeSchema = Joi.object({
  id_token: Joi.string().max(8192).required(),
}).required();

export const forgotPasswordSchema = Joi.object({ email: recoveryEmail }).required();

export const resetPasswordSchema = Joi.object({
  email: recoveryEmail,
  otp: Joi.string().length(6).pattern(/^[0-9]{6}$/).required().messages({
    'string.pattern.base': 'Mã xác minh phải gồm 6 chữ số',
  }),
  password: Joi.string().min(6).custom((value, helpers) => (
    Buffer.byteLength(value, 'utf8') <= 72 ? value : helpers.error('password.bytes')
  )).required().messages({
    'string.min': 'Mật khẩu mới phải có ít nhất 6 ký tự',
    'password.bytes': 'Mật khẩu mới không được vượt quá 72 byte UTF-8',
  }),
}).required();

export const registerSchema = Joi.object({
  full_name: Joi.string().trim().min(2).max(100).required().messages({
    'string.empty': 'Họ tên không được để trống',
    'string.min': 'Họ tên phải có ít nhất 2 ký tự',
    'string.max': 'Họ tên không được vượt quá 100 ký tự',
    'any.required': 'Vui lòng nhập họ tên',
  }),
  email: Joi.string().trim().lowercase().email().max(150).required().messages({
    'string.empty': 'Email không được để trống',
    'string.email': 'Định dạng email không hợp lệ',
    'any.required': 'Vui lòng nhập email',
  }),
  password: Joi.string().min(6).max(100).required().messages({
    'string.empty': 'Mật khẩu không được để trống',
    'string.min': 'Mật khẩu phải có ít nhất 6 ký tự',
    'any.required': 'Vui lòng nhập mật khẩu',
  }),
});

export const loginSchema = Joi.object({
  email: Joi.string().trim().lowercase().email().required().messages({
    'string.empty': 'Email không được để trống',
    'string.email': 'Định dạng email không hợp lệ',
    'any.required': 'Vui lòng nhập email',
  }),
  password: Joi.string().required().messages({
    'string.empty': 'Mật khẩu không được để trống',
    'any.required': 'Vui lòng nhập mật khẩu',
  }),
});

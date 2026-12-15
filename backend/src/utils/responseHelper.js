export function sendSuccess(res, data = null, message = 'Thành công', statusCode = 200) {
  return res.status(statusCode).json({
    success: true,
    message,
    data,
  });
}

export function sendCreated(res, data = null, message = 'Tạo mới thành công') {
  return sendSuccess(res, data, message, 201);
}
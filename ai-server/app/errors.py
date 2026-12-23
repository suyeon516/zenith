"""모든 오류를 {"code": ..., "message": ...} 모양으로 통일합니다."""


class AppError(Exception):
    def __init__(self, status: int, code: str, message: str):
        super().__init__(message)
        self.status = status
        self.code = code
        self.message = message

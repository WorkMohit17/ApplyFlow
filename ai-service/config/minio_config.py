import io
import logging
import threading
from functools import lru_cache

from minio import Minio
from minio.error import S3Error

from .settings import Settings
from .settings import settings as default_settings

logger = logging.getLogger(__name__)


@lru_cache(maxsize=1)
def get_minio_client() -> Minio:
    return Minio(
        endpoint=default_settings.minio_endpoint,
        access_key=default_settings.MINIO_ACCESS_KEY,
        secret_key=default_settings.MINIO_SECRET_KEY,
        secure=default_settings.MINIO_SECURE,
    )


class MinioStorage:
    def __init__(
        self,
        client: Minio | None = None,
        cfg: Settings = default_settings,
    ) -> None:
        self._client = client or get_minio_client()
        self._bucket_name = cfg.MINIO_BUCKET_NAME
        self._bucket_verified = False
        self._lock = threading.Lock()

    @property
    def bucket_name(self) -> str:
        return self._bucket_name

    def ensure_bucket_exists(self) -> None:
        if self._bucket_verified:
            return
        with self._lock:
            if self._bucket_verified:
                return
            try:
                if not self._client.bucket_exists(self._bucket_name):
                    self._client.make_bucket(self._bucket_name)
                    logger.info("Created MinIO bucket '%s'", self._bucket_name)
                self._bucket_verified = True
            except S3Error as exc:
                raise RuntimeError(
                    f"Failed to verify or create MinIO bucket '{self._bucket_name}': {exc}"
                ) from exc

    def download_object(self, storage_key: str) -> bytes:
        if not storage_key or not storage_key.strip():
            raise ValueError("storage_key must not be blank")

        response = None
        try:
            response = self._client.get_object(self._bucket_name, storage_key)
            return response.read()
        except S3Error as exc:
            raise RuntimeError(
                f"Failed to download '{storage_key}' from bucket '{self._bucket_name}': {exc}"
            ) from exc
        finally:
            if response is not None:
                response.close()
                response.release_conn()

    def upload_object(
        self,
        storage_key: str,
        data: bytes,
        content_type: str = "application/octet-stream",
    ) -> str:
        if not storage_key or not storage_key.strip():
            raise ValueError("storage_key must not be blank")

        self.ensure_bucket_exists()
        try:
            self._client.put_object(
                bucket_name=self._bucket_name,
                object_name=storage_key,
                data=io.BytesIO(data),
                length=len(data),
                content_type=content_type,
            )
            logger.info("Uploaded '%s' to bucket '%s'", storage_key, self._bucket_name)
            return storage_key
        except S3Error as exc:
            raise RuntimeError(
                f"Failed to upload '{storage_key}' to bucket '{self._bucket_name}': {exc}"
            ) from exc

    def delete_object(self, storage_key: str) -> None:
        if not storage_key or not storage_key.strip():
            raise ValueError("storage_key must not be blank")
        try:
            self._client.remove_object(self._bucket_name, storage_key)
            logger.info("Deleted '%s' from bucket '%s'", storage_key, self._bucket_name)
        except S3Error as exc:
            raise RuntimeError(
                f"Failed to delete '{storage_key}' from bucket '{self._bucket_name}': {exc}"
            ) from exc


minio_storage = MinioStorage()
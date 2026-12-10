CREATE TABLE IF NOT EXISTS images (

                                      id BIGSERIAL PRIMARY KEY,

                                      file_name VARCHAR(255) NOT NULL,

    format VARCHAR(10) NOT NULL
    CHECK (format IN ('JPEG', 'PNG', 'BMP', 'TIFF', 'GIF')),

    width INT NOT NULL CHECK (width > 0),

    height INT NOT NULL CHECK (height > 0),

    image_data BYTEA NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT now()

    );
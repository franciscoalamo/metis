module github.com/trymetis/metis/e2e/fakes

go 1.27.2

require (
	connectrpc.com/connect/v2 v2.0.1
	github.com/aws/aws-sdk-go-v2 v1.48.2
	github.com/aws/aws-sdk-go-v2/credentials v1.21.5
	github.com/aws/aws-sdk-go-v2/service/iam v1.68.2
	github.com/aws/aws-sdk-go-v2/service/lambda v1.118.2
	github.com/aws/aws-sdk-go-v2/service/s3 v1.116.2
	github.com/aws/aws-sdk-go-v2/service/ses v1.43.2
	github.com/aws/aws-sdk-go-v2/service/sesv2 v1.80.2
	github.com/aws/aws-sdk-go-v2/service/sqs v1.53.2
	github.com/aws/aws-sdk-go-v2/service/sts v1.53.2
	github.com/aws/smithy-go v1.28.11
	github.com/cloudflare/cloudflare-go/v7 v7.14.0
	github.com/google/go-containerregistry v0.22.1
	github.com/trymetis/metis/apps/cli v0.0.0
	google.golang.org/protobuf v1.36.12
)

require (
	github.com/aws/aws-sdk-go-v2/aws/protocol/eventstream v1.7.29 // indirect
	github.com/aws/aws-sdk-go-v2/internal/configsources v1.5.14 // indirect
	github.com/aws/aws-sdk-go-v2/internal/endpoints/v2 v2.8.14 // indirect
	github.com/aws/aws-sdk-go-v2/internal/v4a v1.5.14 // indirect
	github.com/aws/aws-sdk-go-v2/service/internal/accept-encoding v1.13.27 // indirect
	github.com/aws/aws-sdk-go-v2/service/internal/checksum v1.11.15 // indirect
	github.com/aws/aws-sdk-go-v2/service/internal/presigned-url v1.14.14 // indirect
	github.com/aws/aws-sdk-go-v2/service/internal/s3shared v1.20.14 // indirect
	github.com/tidwall/gjson v1.14.4 // indirect
	github.com/tidwall/match v1.1.1 // indirect
	github.com/tidwall/pretty v1.2.1 // indirect
	github.com/tidwall/sjson v1.2.5 // indirect
)

replace github.com/trymetis/metis/apps/cli => ../../apps/cli

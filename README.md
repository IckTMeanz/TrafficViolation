This project is used to detect traffic violation. Web was build with Spring boot and ImageResolveService was written by Python to load trained model to detect and classify traffic violation. Especially, Resnes18 was trained by my own dataset which was collected and created in Roboflow.

* Setup & Configuration
1. Register an ngrok account to obtain an API key, then replace the value of NGROK_API_KEY in the .env file with your own key.
2. Retrieve the trained model download link from ResultModel.txt, download the model, and update the model path accordingly in the configuration.
3. Start the service to generate a public URL (ngrok tunnel).
4. Copy the generated public URL and set it as the value of python.api.url in application.properties.
